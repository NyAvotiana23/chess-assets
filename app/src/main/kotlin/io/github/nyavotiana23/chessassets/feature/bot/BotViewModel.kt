package io.github.nyavotiana23.chessassets.feature.bot

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.BotPlayer
import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.EngineError
import io.github.nyavotiana23.chessassets.core.chess.FenResult
import io.github.nyavotiana23.chessassets.core.chess.GameOutcome
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Pgn
import io.github.nyavotiana23.chessassets.core.chess.PgnGame
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.clock.ChessClock
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlMode
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.clock.TimeSource
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.analysis.pgnDate
import io.github.nyavotiana23.chessassets.feature.clock.BuilderState
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import io.github.nyavotiana23.chessassets.ui.board.moveEvent
import java.util.UUID
import javax.inject.Inject
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The clock ignores presses closer than 150 ms, so an instant reply or a premove waits a little. */
private val MIN_REPLY = 250.milliseconds

enum class ColorChoice { WHITE, BLACK, RANDOM }

data class BotSetup(
    val color: ColorChoice = ColorChoice.WHITE,
    val control: TimeControl? = null,
    /** Not null while a custom time control is being built. */
    val builder: BuilderState? = null,
    val saved: List<SavedTimeControl> = emptyList(),
)

data class BotUiState(
    val started: Boolean = false,
    val setup: BotSetup = BotSetup(),
    val userSide: Side = Side.WHITE,
    val flipped: Boolean = false,
    val thinking: Boolean = false,
    val offeringDraw: Boolean = false,
    val outcome: GameOutcome? = null,
    val showEnd: Boolean = false,
    val clock: ClockState? = null,
    val engineError: Boolean = false,
    val playerName: String = "",
    val gameId: String = "",
    val createdAt: Long = 0,
) {
    val orientation: Side get() = if (flipped) userSide.opposite else userSide

    /** The clock was stopped, by the user or because the app was left; nobody can move. */
    val paused: Boolean get() = outcome == null && clock?.paused == true

    /** The game is on: moves, premoves, takebacks and draw offers are possible. */
    val playable: Boolean get() = started && outcome == null && !paused
}

sealed interface BotAction {
    data class ChangeSetup(val setup: BotSetup) : BotAction
    data class Start(val playerName: String) : BotAction

    data class Board(val intent: BoardIntent) : BotAction

    data object Confirm : BotAction

    data object Cancel : BotAction

    data object Takeback : BotAction

    data object Resign : BotAction

    data object OfferDraw : BotAction

    data object ClaimDraw : BotAction

    data object Retry : BotAction

    data object Flip : BotAction

    data object Rematch : BotAction

    data object Tick : BotAction

    data object PauseResume : BotAction

    /** The app is left: the clock stops, and stays paused when the user comes back (PRD F1.15). */
    data object Background : BotAction

    data object DismissEnd : BotAction
}

sealed interface BotEffect {
    data object DrawDeclined : BotEffect
    data class Feedback(val event: FeedbackEvent) : BotEffect
}

/** What survives process death. */
@Serializable
private data class BotSave(
    val pgn: String,
    val userSide: Side,
    val playerName: String,
    val gameId: String,
    val createdAt: Long,
    val control: TimeControl? = null,
    val clock: ClockState? = null,
    val outcome: GameOutcome? = null,
)

private const val SAVE_KEY = "game"

/** True once the user has a move to take back. */
fun BoardController.userHasMoved(userSide: Side): Boolean = tree.pathTo(currentId).dropLast(1).any { it.position.sideToMove == userSide }

@HiltViewModel
class BotViewModel @Inject constructor(
    private val bot: BotPlayer,
    private val games: GameRepository,
    private val settings: SettingsRepository,
    timeControls: TimeControlRepository,
    private val time: TimeSource,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow(BotUiState())
    val state: StateFlow<BotUiState> = mutableState.asStateFlow()

    private val effectChannel = Channel<BotEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    val board = BoardController()

    private var startPosition: Position =
        saved.get<String>("fen")?.let { (Rules.fromFen(it) as? FenResult.Ok)?.position } ?: Position.START
    private var control: TimeControl? = null
    private var clock: ChessClock? = null
    private var botJob: Job? = null
    private var appSettings = AppSettings()

    private val current get() = state.value
    private val userTurn get() = board.position.sideToMove == current.userSide

    init {
        viewModelScope.launch {
            timeControls.observe().collect { list -> mutableState.update { it.copy(setup = it.setup.copy(saved = list)) } }
        }
        viewModelScope.launch {
            appSettings = settings.settings.first()
            val save = saved.get<String>(SAVE_KEY)?.let { Json.decodeFromString<BotSave>(it) } ?: storedGame()
            if (save != null) restore(save)
            settings.settings.collect {
                appSettings = it
                applySettings()
            }
        }
    }

    fun onAction(action: BotAction) {
        when (action) {
            is BotAction.ChangeSetup -> mutableState.update { it.copy(setup = action.setup) }
            is BotAction.Start -> start(current.setup.color, current.setup.control, action.playerName)
            is BotAction.Board -> onBoard(action.intent)
            BotAction.Confirm -> if (current.playable && !tick()) board.confirm()?.let { userMoved() }
            BotAction.Cancel -> board.cancel()
            BotAction.Takeback -> takeback()
            BotAction.Resign -> if (current.outcome == null) end(GameOutcome.Win(current.userSide.opposite, WinReason.RESIGNATION))
            BotAction.OfferDraw -> offerDraw()
            BotAction.ClaimDraw -> claimDraw()
            BotAction.Retry -> maybeBotMove()
            BotAction.Flip -> mutableState.update { it.copy(flipped = !it.flipped) }
            BotAction.Rematch -> {
                val color = if (current.userSide == Side.WHITE) ColorChoice.BLACK else ColorChoice.WHITE
                start(color, control, current.playerName)
            }
            BotAction.Tick -> tick()
            BotAction.PauseResume -> if (current.paused) resume() else pause()
            BotAction.Background -> pause()
            BotAction.DismissEnd -> mutableState.update { it.copy(showEnd = false) }
        }
    }

    private fun start(color: ColorChoice, timeControl: TimeControl?, playerName: String) {
        botJob?.cancel()
        val side = when (color) {
            ColorChoice.WHITE -> Side.WHITE
            ColorChoice.BLACK -> Side.BLACK
            ColorChoice.RANDOM -> if (Random.nextBoolean()) Side.WHITE else Side.BLACK
        }
        control = timeControl
        clock = timeControl?.let { ChessClock(it, time).apply { start(startPosition.sideToMove) } }
        val createdAt = System.currentTimeMillis()
        board.load(GameTree.start(startPosition))
        mutableState.update {
            BotUiState(
                started = true,
                setup = it.setup,
                userSide = side,
                clock = clock?.state?.value,
                playerName = playerName,
                gameId = UUID.randomUUID().toString(),
                createdAt = createdAt,
            )
        }
        applySettings()
        send(FeedbackEvent.GAME_START)
        persist()
        // A start position may already be finished.
        if (!checkEnd()) maybeBotMove()
    }

    private fun applySettings() {
        board.confirmMoves = appSettings.gameplay.moveConfirmation
        board.premoveSide = current.userSide.takeIf { appSettings.gameplay.premoves }
    }

    private fun onBoard(intent: BoardIntent) {
        if (!current.playable || current.offeringDraw) return
        // Out of turn the board only takes premoves.
        if (!userTurn && board.premoveSide == null) return
        if (tick()) return
        board.onIntent(intent)?.let { userMoved() }
    }

    private fun userMoved() {
        clock?.press(current.userSide)
        if (!afterMove()) maybeBotMove()
    }

    /** Publishes and saves the move just played; true when it ends the game. */
    private fun afterMove(): Boolean {
        val node = board.node
        send(moveEvent(board.tree.node(requireNotNull(node.parent)).position, requireNotNull(node.move), node.position))
        mutableState.update { it.copy(clock = clock?.state?.value) }
        if (checkEnd()) return true
        persist()
        return false
    }

    private fun checkEnd(): Boolean {
        val outcome = Rules.outcome(board.history) ?: return false
        end(outcome)
        return true
    }

    private fun maybeBotMove() {
        if (!current.playable || userTurn) return
        botJob?.cancel()
        mutableState.update { it.copy(thinking = true, engineError = false) }
        botJob = viewModelScope.launch {
            val move = try {
                searchMove()
            } catch (_: EngineError) {
                mutableState.update { it.copy(thinking = false, engineError = true) }
                return@launch
            }
            if (tick()) return@launch
            mutableState.update { it.copy(thinking = false) }
            if (!board.play(move)) {
                mutableState.update { it.copy(engineError = true) }
                return@launch
            }
            clock?.press(current.userSide.opposite)
            if (afterMove() || board.premove == null) return@launch
            if (clock != null) delay(MIN_REPLY)
            if (!tick()) board.playPremove()?.let { userMoved() }
        }
    }

    private suspend fun searchMove(): Move = coroutineScope {
        val minimum = async { delay(MIN_REPLY) }
        bot.chooseMove(startPosition.fen, board.uciMoves, searchLimit()).also { minimum.await() }
    }

    private fun searchLimit(): SearchLimit {
        val running = clock ?: return SearchLimit.MoveTime(appSettings.engine.botTimePerMoveMs)
        val now = running.refresh()
        val timeControl = requireNotNull(control)
        fun increment(side: Side): Long {
            val periods = if (side == Side.WHITE) timeControl.white else timeControl.black
            return when (val mode = periods[now[side].periodIndex.coerceIn(periods.indices)].mode) {
                is TimeControlMode.Fischer -> mode.increment.inWholeMilliseconds
                is TimeControlMode.Bronstein -> mode.delay.inWholeMilliseconds
                is TimeControlMode.SimpleDelay -> mode.delay.inWholeMilliseconds
                else -> 0
            }
        }
        return SearchLimit.Clock(
            now.white.remaining.inWholeMilliseconds.coerceAtLeast(1),
            now.black.remaining.inWholeMilliseconds.coerceAtLeast(1),
            increment(Side.WHITE),
            increment(Side.BLACK),
        )
    }

    /** Refreshes the clock; true when a flag has ended the game. */
    private fun tick(): Boolean {
        val running = clock ?: return false
        if (current.outcome != null) return true
        val before = running.state.value
        val now = running.refresh()
        mutableState.update { it.copy(clock = now) }
        val threshold = appSettings.clock.lowTimeThresholdMs.milliseconds
        val side = current.userSide
        if (now.running && !before.isLowTime(side, threshold) && now.isLowTime(side, threshold)) send(FeedbackEvent.LOW_TIME)
        val flagged = now.flagged ?: return false
        send(FeedbackEvent.FLAG)
        end(Rules.timeout(board.position, flagged))
        return true
    }

    private fun pause() {
        if (clock == null || tick()) return
        // The engine must not use the pause to think; its search starts again with the clock.
        botJob?.cancel()
        clock?.pause()
        mutableState.update { it.copy(clock = clock?.state?.value, thinking = false, offeringDraw = false) }
        persist()
    }

    private fun resume() {
        clock?.resume()
        mutableState.update { it.copy(clock = clock?.state?.value) }
        maybeBotMove()
    }

    private fun takeback() {
        val side = current.userSide
        if (!current.playable || !board.userHasMoved(side) || tick()) return
        botJob?.cancel()
        val botToMove = !userTurn
        board.takeback(if (botToMove) 1 else 2)
        mutableState.update { it.copy(thinking = false, offeringDraw = false, engineError = false) }
        if (botToMove) giveClockBack(side)
        persist()
    }

    /** The bot had not replied: its clock is running and the user's must run again, without an increment. */
    private fun giveClockBack(side: Side) {
        val timeControl = control ?: return
        val now = clock?.refresh() ?: return
        clock = ChessClock(timeControl, time, now.copy(active = side, turnElapsed = 0.milliseconds)).apply { resume() }
        mutableState.update { it.copy(clock = clock?.state?.value) }
    }

    private fun offerDraw() {
        if (!current.playable || !userTurn || current.offeringDraw) return
        board.cancel()
        mutableState.update { it.copy(offeringDraw = true) }
        botJob = viewModelScope.launch {
            val accepted = try {
                bot.acceptsDraw(startPosition.fen, board.uciMoves, current.userSide.opposite)
            } catch (_: EngineError) {
                false
            }
            mutableState.update { it.copy(offeringDraw = false) }
            if (tick()) return@launch
            if (accepted) end(GameOutcome.Draw(DrawReason.AGREEMENT)) else effectChannel.send(BotEffect.DrawDeclined)
        }
    }

    private fun claimDraw() {
        if (current.outcome != null || !userTurn) return
        Rules.claimableDraw(board.history)?.let { end(GameOutcome.Draw(it)) }
    }

    private fun end(outcome: GameOutcome) {
        if (current.outcome != null) return
        clock?.pause()
        board.cancel()
        mutableState.update {
            it.copy(outcome = outcome, showEnd = true, thinking = false, offeringDraw = false, clock = clock?.state?.value)
        }
        botJob?.cancel()
        send(FeedbackEvent.GAME_END)
        persist()
    }

    private fun send(event: FeedbackEvent) {
        effectChannel.trySend(BotEffect.Feedback(event))
    }

    private fun game(): PgnGame = current.toPgnGame(board.tree, current.createdAt)

    /** Keeps the game for process death and, once a move is played, in the library. */
    private fun persist() {
        val state = current
        if (!state.started) return
        val game = game()
        val pgn = Pgn.write(game)
        val save = BotSave(
            pgn = pgn,
            userSide = state.userSide,
            playerName = state.playerName,
            gameId = state.gameId,
            createdAt = state.createdAt,
            control = control,
            clock = clock?.refresh(),
            outcome = state.outcome,
        )
        saved[SAVE_KEY] = Json.encodeToString(save)
        val id = GameId(state.gameId)
        val hasMoves = board.uciMoves.isNotEmpty()
        val entry = SavedGame(
            id,
            pgn,
            game.tags.getValue("White"),
            game.tags.getValue("Black"),
            game.result,
            GameSource.BOT,
            createdAt = state.createdAt,
        )
        viewModelScope.launch { if (hasMoves) games.save(entry) else games.delete(id) }
    }

    /**
     * The unfinished library game the screen was opened for (the "Continue" row of the home screen).
     * ponytail: the library keeps no clock, so the game goes on without one.
     */
    private suspend fun storedGame(): BotSave? {
        val game = saved.get<String>("gameId")?.let { games.get(GameId(it)) }?.takeIf { it.result == null } ?: return null
        val side = if (game.white == BOT_NAME) Side.BLACK else Side.WHITE
        return BotSave(game.pgn, side, if (side == Side.WHITE) game.white else game.black, game.id.value, game.createdAt)
    }

    private fun restore(save: BotSave) {
        val game = Pgn.parseAll(save.pgn).firstOrNull() ?: return
        startPosition = game.tree.root.position
        control = save.control
        clock = control?.let { ChessClock(it, time, save.clock) }
        board.load(game.tree, game.tree.mainLine().last().id)
        mutableState.update {
            it.copy(
                started = true,
                userSide = save.userSide,
                playerName = save.playerName,
                gameId = save.gameId,
                createdAt = save.createdAt,
                outcome = save.outcome,
                clock = clock?.state?.value,
            )
        }
        applySettings()
        maybeBotMove()
    }

    companion object {
        const val BOT_NAME = "Stockfish"
    }
}

private fun BotUiState.toPgnGame(tree: GameTree, createdAt: Long): PgnGame {
    val white = if (userSide == Side.WHITE) playerName else BotViewModel.BOT_NAME
    val black = if (userSide == Side.BLACK) playerName else BotViewModel.BOT_NAME
    val tags = mapOf("Event" to "Bot game", "Date" to pgnDate(createdAt), "White" to white, "Black" to black)
    return PgnGame(tags, tree, outcome?.result)
}

/** The finished game as shared text. */
internal fun BotUiState.pgn(tree: GameTree): String = Pgn.write(toPgnGame(tree, createdAt))
