package io.github.nyavotiana23.chessassets.feature.bot

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.BotPlayer
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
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
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.clock.ChessClock
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlMode
import io.github.nyavotiana23.chessassets.core.clock.TimeControlPresets
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.clock.TimeSource
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.analysis.engineOptions
import io.github.nyavotiana23.chessassets.feature.analysis.pgnDate
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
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
import kotlinx.serialization.json.Json

/** The clock ignores presses closer than 150 ms, so an instant reply or a premove waits a little. */
private val MIN_REPLY = 250.milliseconds

enum class ColorChoice { WHITE, BLACK, RANDOM }

data class BotUiState(
    val started: Boolean = false,
    val controls: List<TimeControl> = TimeControlPresets.all.map { it.control },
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
}

sealed interface BotAction {
    data class Start(val color: ColorChoice, val control: TimeControl?, val playerName: String) : BotAction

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

    /** The screen is going to the background. */
    data object SaveClock : BotAction

    data object DismissEnd : BotAction
}

sealed interface BotEffect {
    data object DrawDeclined : BotEffect
}

/** True once the user has a move to take back. */
fun BoardController.userHasMoved(userSide: Side): Boolean = tree.pathTo(currentId).dropLast(1).any { it.position.sideToMove == userSide }

@HiltViewModel
class BotViewModel @Inject constructor(
    private val bot: BotPlayer,
    private val engine: ChessEngine,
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

    private val startPosition: Position =
        saved.get<String>("fen")?.let { (Rules.fromFen(it) as? FenResult.Ok)?.position } ?: Position.START
    private var control: TimeControl? = null
    private var clock: ChessClock? = null
    private var botJob: Job? = null
    private var appSettings = AppSettings()

    private val current get() = state.value
    private val userTurn get() = board.position.sideToMove == current.userSide

    init {
        viewModelScope.launch {
            timeControls.observe().collect { saved ->
                mutableState.update { it.copy(controls = TimeControlPresets.all.map { p -> p.control } + saved.map { s -> s.control }) }
            }
        }
        viewModelScope.launch {
            appSettings = settings.settings.first()
            if (saved.get<Boolean>("started") == true) restore()
        }
    }

    fun onAction(action: BotAction) {
        when (action) {
            is BotAction.Start -> viewModelScope.launch {
                appSettings = settings.settings.first()
                start(action.color, action.control, action.playerName)
            }
            is BotAction.Board -> onBoard(action.intent)
            BotAction.Confirm -> if (current.outcome == null && !tick()) board.confirm()?.let { userMoved() }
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
            BotAction.SaveClock -> saveClock()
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
        applySettings(side)
        mutableState.update {
            BotUiState(
                started = true,
                controls = it.controls,
                userSide = side,
                clock = clock?.state?.value,
                playerName = playerName,
                gameId = UUID.randomUUID().toString(),
                createdAt = createdAt,
            )
        }
        persist()
        // A start position may already be finished.
        if (!checkEnd()) maybeBotMove()
    }

    private fun applySettings(userSide: Side) {
        board.confirmMoves = appSettings.gameplay.moveConfirmation
        board.premoveSide = userSide.takeIf { appSettings.gameplay.premoves }
    }

    private fun onBoard(intent: BoardIntent) {
        if (!current.started || current.outcome != null || current.offeringDraw) return
        // Out of turn the board only takes premoves.
        if (!userTurn && board.premoveSide == null) return
        if (tick()) return
        board.onIntent(intent)?.let { userMoved() }
    }

    private fun userMoved() {
        clock?.press(current.userSide)
        if (!afterMove()) maybeBotMove()
    }

    /** Publishes and saves the new position; true when it ends the game. */
    private fun afterMove(): Boolean {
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
        if (!current.started || current.outcome != null || userTurn) return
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
        engine.configure(appSettings.engine.engineOptions())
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
        val now = running.refresh()
        mutableState.update { it.copy(clock = now) }
        val flagged = now.flagged ?: return false
        // ponytail: a lone king cannot win on time; other cannot-mate cases are not detected.
        val canWin = board.position.pieces().values.any { it.side != flagged && it.type != PieceType.KING }
        end(
            if (canWin) {
                GameOutcome.Win(flagged.opposite, WinReason.TIMEOUT)
            } else {
                GameOutcome.Draw(DrawReason.INSUFFICIENT_MATERIAL)
            },
        )
        return true
    }

    private fun takeback() {
        val side = current.userSide
        if (current.outcome != null || !board.userHasMoved(side) || tick()) return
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
        if (current.outcome != null || !userTurn || current.offeringDraw) return
        board.cancel()
        mutableState.update { it.copy(offeringDraw = true) }
        botJob = viewModelScope.launch {
            val accepted = try {
                engine.configure(appSettings.engine.engineOptions())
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
        persist()
    }

    private fun game(): PgnGame = current.toPgnGame(board.tree, current.createdAt)

    /** Keeps the game for process death and, once a move is played, in the library. */
    private fun persist() {
        val state = current
        if (!state.started) return
        val game = game()
        val pgn = Pgn.write(game)
        saved["started"] = true
        saved["pgn"] = pgn
        saved["userSide"] = state.userSide.name
        saved["playerName"] = state.playerName
        saved["gameId"] = state.gameId
        saved["createdAt"] = state.createdAt
        saved["control"] = control?.let { Json.encodeToString(TimeControl.serializer(), it) }
        saved["outcome"] = state.outcome?.encode()
        saveClock()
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

    private fun saveClock() {
        saved["clock"] = clock?.refresh()?.let { Json.encodeToString(ClockState.serializer(), it) }
    }

    private fun restore() {
        val game = Pgn.parseAll(saved.get<String>("pgn").orEmpty()).firstOrNull() ?: return
        val side = Side.valueOf(saved.get<String>("userSide") ?: return)
        control = saved.get<String>("control")?.let { Json.decodeFromString(TimeControl.serializer(), it) }
        val clockState = saved.get<String>("clock")?.let { Json.decodeFromString(ClockState.serializer(), it) }
        clock = control?.let { ChessClock(it, time, clockState) }
        val outcome = saved.get<String>("outcome")?.let(::decodeOutcome)
        if (outcome == null) clock?.resume()
        board.load(game.tree, game.tree.mainLine().last().id)
        applySettings(side)
        mutableState.update {
            it.copy(
                started = true,
                userSide = side,
                playerName = saved["playerName"] ?: "",
                gameId = saved["gameId"] ?: UUID.randomUUID().toString(),
                createdAt = saved["createdAt"] ?: 0L,
                outcome = outcome,
                clock = clock?.state?.value,
            )
        }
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
    return PgnGame(tags, tree, outcome?.result())
}

/** The finished game as shared text. */
internal fun BotUiState.pgn(tree: GameTree): String = Pgn.write(toPgnGame(tree, createdAt))

private fun GameOutcome.result(): GameResult = when (this) {
    is GameOutcome.Win -> if (winner == Side.WHITE) GameResult.WHITE_WINS else GameResult.BLACK_WINS
    is GameOutcome.Draw -> GameResult.DRAW
}

private fun GameOutcome.encode(): String = when (this) {
    is GameOutcome.Win -> "${winner.name}:${reason.name}"
    is GameOutcome.Draw -> reason.name
}

private fun decodeOutcome(text: String): GameOutcome = if (':' in text) {
    GameOutcome.Win(Side.valueOf(text.substringBefore(':')), WinReason.valueOf(text.substringAfter(':')))
} else {
    GameOutcome.Draw(DrawReason.valueOf(text))
}
