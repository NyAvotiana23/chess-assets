package io.github.nyavotiana23.chessassets.feature.play

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.FenResult
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Pgn
import io.github.nyavotiana23.chessassets.core.chess.PgnGame
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.clock.ChessClock
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.clock.TimeSource
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.OrientationMode
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardInteraction
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import io.github.nyavotiana23.chessassets.ui.board.moveEvent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private const val SAVE_KEY = "game"

@HiltViewModel
class PlayViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val settingsRepository: SettingsRepository,
    private val games: GameRepository,
    timeControls: TimeControlRepository,
    private val time: TimeSource,
) : ViewModel() {
    private var startPosition: Position = Position.START
    private var controller = BoardController()
    private var chessClock: ChessClock? = null
    private var control: TimeControl? = null
    private var clockHistory = emptyList<ClockState>()
    private var gameId = ""
    private var createdAt = 0L

    /** The finished game is in the library; writing it again would drop what was added there since (review, names). */
    private var archived = false

    private val mutableState = MutableStateFlow(PlayUiState())
    val state = mutableState.asStateFlow()

    private val effectChannel = Channel<PlayEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    init {
        val fen = savedStateHandle.get<String>("fen")
        if (fen != null) {
            when (val parsed = Rules.fromFen(fen)) {
                is FenResult.Ok -> startPosition = parsed.position
                else -> mutableState.update { it.copy(setup = it.setup.copy(invalidFen = true)) }
            }
        }
        val save = savedStateHandle.get<String>(SAVE_KEY)?.let { runCatching { Json.decodeFromString<PlaySave>(it) }.getOrNull() }
        if (save != null) restore(save)
        viewModelScope.launch {
            // The default orientation of the setup screen.
            val defaults = settingsRepository.settings.first().gameplay.orientation
            if (!state.value.started) mutableState.update { it.copy(setup = it.setup.copy(orientation = defaults)) }
            settingsRepository.settings.collect { settings ->
                controller.confirmMoves = settings.gameplay.moveConfirmation
                mutableState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            timeControls.observe().collect { list -> mutableState.update { it.copy(setup = it.setup.copy(saved = list)) } }
        }
    }

    fun onAction(action: PlayAction) {
        val now = state.value
        when (action) {
            is PlayAction.ChangeSetup -> mutableState.update { it.copy(setup = action.setup) }
            is PlayAction.Start -> start(
                action.white,
                action.black,
                now.setup.orientation,
                bottomFor(now.setup.orientation),
                now.setup.control,
            )
            is PlayAction.Board -> board { controller.onIntent(action.intent) }
            PlayAction.ConfirmMove -> board { controller.confirm() }
            PlayAction.CancelMove -> {
                controller.cancel()
                publish()
            }
            is PlayAction.Takeback -> if (now.ending == null && now.plies > 0) {
                if (now.orientation == OrientationMode.TABLE && now.settings.gameplay.confirmTakeback) {
                    mutableState.update { it.copy(dialog = PlayDialog.Takeback(action.by)) }
                } else {
                    takeback(action.by)
                }
            }
            is PlayAction.Resign -> ask(PlayDialog.Resign(action.by))
            is PlayAction.OfferDraw -> ask(PlayDialog.DrawOffer(action.by))
            PlayAction.ClaimDraw -> now.claim?.let { if (now.ending == null) end(Ending(draw = it)) }
            PlayAction.Accept -> accept()
            PlayAction.Dismiss -> mutableState.update { it.copy(dialog = null) }
            PlayAction.Tick -> tick()
            PlayAction.PauseResume -> chessClock?.let { clock ->
                tick()
                if (clock.state.value.running) {
                    clock.pause()
                } else if (state.value.ending == null) {
                    clock.resume()
                }
                publish()
                persist()
            }
            PlayAction.Background -> chessClock?.let { clock ->
                tick()
                clock.pause()
                publish()
                persist()
            }
            is PlayAction.Orient -> {
                val bottom = if (action.mode == OrientationMode.TABLE) now.bottom else bottomFor(action.mode)
                mutableState.update { it.copy(orientation = action.mode, bottom = bottom) }
                publish()
                persist()
            }
            PlayAction.Rematch -> rematch()
            PlayAction.Share -> effectChannel.trySend(PlayEffect.Share(pgn()))
            PlayAction.Analyse -> effectChannel.trySend(PlayEffect.Analyse(gameId))
        }
    }

    private fun bottomFor(mode: OrientationMode): Side = if (mode == OrientationMode.FIXED_BLACK) Side.BLACK else Side.WHITE

    private fun start(white: String, black: String, orientation: OrientationMode, bottom: Side, timeControl: TimeControl?) {
        controller = newController(GameTree.start(startPosition))
        control = timeControl
        chessClock = timeControl?.let { ChessClock(it, time) }
        clockHistory = emptyList()
        gameId = UUID.randomUUID().toString()
        createdAt = System.currentTimeMillis()
        archived = false
        mutableState.update {
            it.copy(
                started = true,
                white = white,
                black = black,
                orientation = orientation,
                bottom = bottom,
                ending = null,
                dialog = null,
            )
        }
        send(FeedbackEvent.GAME_START)
        val immediate = Rules.outcome(controller.history)
        if (immediate != null) {
            end(Ending.of(immediate))
        } else {
            publish()
            persist()
        }
    }

    private fun newController(tree: GameTree) = BoardController(tree).also {
        it.confirmMoves = state.value.settings.gameplay.moveConfirmation
    }

    private fun restore(save: PlaySave) {
        val tree = Pgn.parseAll(save.pgn).firstOrNull()?.tree ?: return
        startPosition = tree.root.position
        controller = newController(tree)
        controller.toEnd()
        control = save.control
        chessClock = save.control?.let { ChessClock(it, time, save.clock) }
        clockHistory = save.clockHistory
        gameId = save.gameId
        createdAt = save.createdAt
        archived = save.ending != null
        mutableState.update {
            it.copy(
                started = true,
                white = save.white,
                black = save.black,
                orientation = save.orientation,
                bottom = save.bottom,
                ending = save.ending,
            )
        }
        publish()
    }

    /** Runs a board intent that may produce a move. A move made after the flag fell does not count. */
    private fun board(intent: () -> Move?) {
        if (!state.value.started || state.value.ending != null || chessClock?.state?.value?.paused == true) return
        tick()
        if (state.value.ending != null) return
        val before = controller.position
        val clockBefore = chessClock?.state?.value
        val move = intent()
        if (move == null) {
            publish()
            return
        }
        chessClock?.let { clock ->
            clockHistory = clockHistory + checkNotNull(clockBefore)
            clock.press(before.sideToMove)
        }
        send(moveEvent(before, move, controller.position))
        val outcome = Rules.outcome(controller.history)
        if (outcome != null) {
            end(Ending.of(outcome))
        } else {
            publish()
            persist()
        }
    }

    private fun tick() {
        val clock = chessClock ?: return
        if (state.value.ending != null) return
        val before = clock.state.value
        val after = clock.refresh()
        mutableState.update { it.copy(clock = after) }
        val flagged = after.flagged
        val side = after.active
        if (flagged != null) {
            send(FeedbackEvent.FLAG)
            end(timeout(flagged))
        } else if (side != null && after.running) {
            val threshold = state.value.settings.clock.lowTimeThresholdMs.milliseconds
            if (!before.isLowTime(side, threshold) && after.isLowTime(side, threshold)) send(FeedbackEvent.LOW_TIME)
        }
    }

    /** FIDE 6.9: no win on time for a side that cannot mate. */
    private fun timeout(flagged: Side): Ending {
        val pieces = controller.position.pieces().values
        fun of(side: Side) = pieces.filter { it.side == side && it.type != PieceType.KING }
        val winner = flagged.opposite
        val material = of(winner)
        val minor = setOf(Piece(winner, PieceType.BISHOP), Piece(winner, PieceType.KNIGHT))
        // ponytail: covers the bare king and the lone minor against a bare king; rarer dead material counts as a win.
        val cannotMate = material.isEmpty() || (material.size == 1 && material.single() in minor && of(flagged).isEmpty())
        return if (cannotMate) Ending(draw = DrawReason.INSUFFICIENT_MATERIAL) else Ending(winner = winner, win = WinReason.TIMEOUT)
    }

    private fun ask(dialog: PlayDialog) {
        if (state.value.ending == null) mutableState.update { it.copy(dialog = dialog) }
    }

    private fun accept() {
        val dialog = state.value.dialog ?: return
        mutableState.update { it.copy(dialog = null) }
        if (state.value.ending != null) return
        when (dialog) {
            is PlayDialog.Resign -> end(Ending(winner = dialog.by.opposite, win = WinReason.RESIGNATION))
            is PlayDialog.DrawOffer -> end(Ending(draw = DrawReason.AGREEMENT))
            is PlayDialog.Takeback -> takeback(dialog.by)
        }
    }

    /** In table mode [by] gets their last move back; otherwise the last move is undone. */
    private fun takeback(by: Side) {
        val table = state.value.orientation == OrientationMode.TABLE
        val count = minOf(if (table && controller.position.sideToMove == by) 2 else 1, state.value.plies)
        if (count <= 0) return
        controller.takeback(count)
        val timeControl = control
        if (timeControl != null && clockHistory.size >= count) {
            val snapshot = clockHistory[clockHistory.size - count]
            clockHistory = clockHistory.dropLast(count)
            chessClock = ChessClock(timeControl, time, snapshot).also { it.resume() }
        }
        publish()
        persist()
    }

    private fun end(ending: Ending) {
        chessClock?.pause()
        controller.cancel()
        mutableState.update { it.copy(ending = ending, dialog = null) }
        send(FeedbackEvent.GAME_END)
        publish()
        persist()
    }

    private fun rematch() {
        val now = state.value
        val orientation = when (now.orientation) {
            OrientationMode.FIXED_WHITE -> OrientationMode.FIXED_BLACK
            OrientationMode.FIXED_BLACK -> OrientationMode.FIXED_WHITE
            else -> now.orientation
        }
        val bottom = if (orientation == OrientationMode.AUTO_FLIP) Side.WHITE else now.bottom.opposite
        start(now.black, now.white, orientation, bottom, control)
    }

    private fun publish() {
        val now = state.value
        val position = controller.position
        val clock = chessClock?.state?.value
        val playing = now.ending == null && clock?.paused != true
        val orientation = if (now.orientation == OrientationMode.AUTO_FLIP) position.sideToMove else now.bottom
        mutableState.update {
            it.copy(
                board = controller.boardState(
                    orientation = orientation,
                    interaction = if (playing) BoardInteraction.SIDE_TO_MOVE else BoardInteraction.NONE,
                    rotatedSide = now.bottom.opposite.takeIf { now.orientation == OrientationMode.TABLE },
                ),
                tree = controller.tree,
                current = controller.currentId,
                position = position,
                clock = clock,
                claim = if (now.ending == null) Rules.claimableDraw(controller.history) else null,
                pendingMove = controller.pending != null,
            )
        }
    }

    private fun pgn(): String {
        val now = state.value
        val date = DateTimeFormatter.ofPattern("yyyy.MM.dd").format(Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault()))
        val tags = mapOf("Event" to "Chess Assets", "Date" to date, "White" to now.white, "Black" to now.black)
        return Pgn.write(PgnGame(tags, controller.tree, now.ending?.result))
    }

    private fun savedGame() = SavedGame(
        id = GameId(gameId),
        pgn = pgn(),
        white = state.value.white,
        black = state.value.black,
        result = state.value.ending?.result,
        source = GameSource.LOCAL,
        createdAt = createdAt,
    )

    /** Keeps the game for process death and, once it has a move or a result, in the library (PRD F7.6). */
    private fun persist() {
        val now = state.value
        val save = PlaySave(
            pgn = pgn(),
            white = now.white,
            black = now.black,
            orientation = now.orientation,
            bottom = now.bottom,
            gameId = gameId,
            createdAt = createdAt,
            control = control,
            clock = chessClock?.state?.value,
            clockHistory = clockHistory,
            ending = now.ending,
        )
        savedStateHandle[SAVE_KEY] = Json.encodeToString(save)
        if (archived) return
        archived = now.ending != null
        val worthKeeping = now.ending != null || now.plies > 0
        val game = savedGame()
        viewModelScope.launch { if (worthKeeping) games.save(game) else games.delete(game.id) }
    }

    private fun send(event: FeedbackEvent) {
        effectChannel.trySend(PlayEffect.Feedback(event))
    }
}
