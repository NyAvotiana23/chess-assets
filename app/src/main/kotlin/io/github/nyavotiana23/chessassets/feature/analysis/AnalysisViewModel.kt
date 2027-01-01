package io.github.nyavotiana23.chessassets.feature.analysis

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.AnalysisInfo
import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.EngineError
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.FenResult
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.GameReview
import io.github.nyavotiana23.chessassets.core.chess.GameReviewService
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.MoveClassification
import io.github.nyavotiana23.chessassets.core.chess.NodeId
import io.github.nyavotiana23.chessassets.core.chess.Pgn
import io.github.nyavotiana23.chessassets.core.chess.PgnGame
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.ReviewProgress
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** When the live analysis stops by itself. */
enum class EngineLimit(val limit: SearchLimit) {
    INFINITE(SearchLimit.Infinite),
    TEN_SECONDS(SearchLimit.MoveTime(10_000)),
    DEPTH_20(SearchLimit.Depth(20)),
}

data class LineMove(val move: Move, val label: String)

/** [score] is from White's point of view. */
data class EngineLine(val score: EngineScore, val moves: List<LineMove>)

data class EngineView(val depth: Int, val nps: Long, val lines: List<EngineLine>)

/** A position reached by an engine line, shown without touching the game. */
data class Preview(val position: Position, val lastMove: Move)

enum class AnalysisMessage { INVALID_PGN, INVALID_FEN, ILLEGAL_FEN, ENGINE_ERROR, SAVED, FILE_ERROR }

data class AnalysisUiState(
    val tags: Map<String, String> = emptyMap(),
    val result: GameResult? = null,
    val gameId: String? = null,
    val engineOn: Boolean = false,
    val multiPv: Int = 3,
    val limit: EngineLimit = EngineLimit.INFINITE,
    val engine: EngineView? = null,
    val preview: Preview? = null,
    val flipped: Boolean = false,
    /** User arrows of the shown position with their colour, 0 until [ARROW_COLORS]; from == to is a circle. */
    val arrows: Map<Pair<Square, Square>, Int> = emptyMap(),
    val review: GameReview? = null,
    /** The main line [review] belongs to; the review is hidden once the line changes. */
    val reviewLine: List<NodeId> = emptyList(),
    /** Moves done and total while a review runs. */
    val reviewing: Pair<Int, Int>? = null,
    /** Games of a multi-game PGN waiting for a choice. */
    val chooser: List<PgnGame> = emptyList(),
)

/** DESIGN §3.3. */
const val ARROW_COLORS = 4

sealed interface AnalysisAction {
    data class Board(val intent: BoardIntent) : AnalysisAction

    data class Select(val id: NodeId) : AnalysisAction

    data object Start : AnalysisAction

    data object Back : AnalysisAction

    data object Forward : AnalysisAction

    data object End : AnalysisAction

    data object Flip : AnalysisAction

    data class Engine(val on: Boolean) : AnalysisAction

    data class Lines(val count: Int) : AnalysisAction

    data class Limit(val limit: EngineLimit) : AnalysisAction

    /** Shows the position after the move [index] of the engine line [line]. */
    data class PreviewLine(val line: Int, val index: Int) : AnalysisAction

    data object ClosePreview : AnalysisAction

    data object Promote : AnalysisAction

    data object Delete : AnalysisAction

    data class LoadPgn(val text: String) : AnalysisAction

    data class LoadFen(val text: String) : AnalysisAction

    data class Choose(val index: Int) : AnalysisAction

    data object DismissChooser : AnalysisAction

    data object Review : AnalysisAction

    data object CancelReview : AnalysisAction

    data object SaveToLibrary : AnalysisAction

    data object FileError : AnalysisAction

    /** The screen came to the foreground. */
    data object Resume : AnalysisAction

    data object Pause : AnalysisAction
}

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val engine: ChessEngine,
    private val reviews: GameReviewService,
    private val games: GameRepository,
    private val settings: SettingsRepository,
    private val dispatchers: DispatcherProvider,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AnalysisUiState())
    val state: StateFlow<AnalysisUiState> = mutableState.asStateFlow()

    private val messageChannel = Channel<AnalysisMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    val board = BoardController()

    private var appSettings = AppSettings()
    private var engineJob: Job? = null
    private var reviewJob: Job? = null
    private var resumed = true

    private val current get() = state.value

    init {
        viewModelScope.launch {
            appSettings = settings.settings.first()
            mutableState.update { it.copy(multiPv = appSettings.engine.multiPv.coerceIn(1, 5)) }
            open()
            settings.settings.collect { appSettings = it }
        }
    }

    /** The saved instance state wins over the route arguments. */
    private suspend fun open() {
        val kept = saved.get<String>(KEPT_PGN)
        val gameId = saved.get<String>("gameId")
        if (kept != null) {
            val game = Pgn.parseAll(kept).firstOrNull() ?: return
            // Read before loading, which saves the start position.
            val path = saved.get<String>("path").orEmpty()
            val flipped = saved["flipped"] ?: false
            val engineOn = saved["engineOn"] ?: false
            load(game, gameId, saved.get<String>("review")?.let(::decodeReview))
            path.split(' ').filter { it.isNotEmpty() }.forEach { uci ->
                board.node.children.firstOrNull { board.tree.node(it).move?.uci == uci }?.let(board::goTo)
            }
            mutableState.update { it.copy(flipped = flipped) }
            setEngine(engineOn)
            persist()
            return
        }
        val fen = saved.get<String>("fen")
        val pgn = saved.get<String>("pgn")
        when {
            gameId != null -> games.get(GameId(gameId))?.let { entry ->
                val game = Pgn.parseAll(entry.pgn).firstOrNull() ?: return
                load(game, gameId, entry.reviewJson?.let(::decodeReview))
            }
            // A line from the opening explorer: its last position is the one to analyse (PRD F5.7).
            pgn != null -> {
                loadPgn(pgn)
                move { board.toEnd() }
            }
            fen != null -> loadFen(fen)
        }
    }

    fun onAction(action: AnalysisAction) {
        when (action) {
            is AnalysisAction.Board -> onBoard(action.intent)
            is AnalysisAction.Select -> move { board.goTo(action.id) }
            AnalysisAction.Start -> move { board.toStart() }
            AnalysisAction.Back -> move { board.back() }
            AnalysisAction.Forward -> move { board.forward() }
            AnalysisAction.End -> move { board.toEnd() }
            AnalysisAction.Flip -> {
                mutableState.update { it.copy(flipped = !it.flipped) }
                persist()
            }
            is AnalysisAction.Engine -> setEngine(action.on)
            is AnalysisAction.Lines -> {
                mutableState.update { it.copy(multiPv = action.count.coerceIn(1, 5)) }
                restartEngine()
            }
            is AnalysisAction.Limit -> {
                mutableState.update { it.copy(limit = action.limit) }
                restartEngine()
            }
            is AnalysisAction.PreviewLine -> preview(action.line, action.index)
            AnalysisAction.ClosePreview -> mutableState.update { it.copy(preview = null) }
            AnalysisAction.Promote -> move { board.load(board.tree.promoteVariation(board.currentId), board.currentId) }
            AnalysisAction.Delete -> delete()
            is AnalysisAction.LoadPgn -> viewModelScope.launch { loadPgn(action.text) }
            is AnalysisAction.LoadFen -> loadFen(action.text)
            is AnalysisAction.Choose -> current.chooser.getOrNull(action.index)?.let { load(it) }
            AnalysisAction.DismissChooser -> mutableState.update { it.copy(chooser = emptyList()) }
            AnalysisAction.Review -> review()
            AnalysisAction.CancelReview -> {
                reviewJob?.cancel()
                mutableState.update { it.copy(reviewing = null) }
                restartEngine()
            }
            AnalysisAction.SaveToLibrary -> viewModelScope.launch {
                save()
                messageChannel.send(AnalysisMessage.SAVED)
            }
            AnalysisAction.FileError -> message(AnalysisMessage.FILE_ERROR)
            AnalysisAction.Resume -> {
                if (!resumed) {
                    resumed = true
                    restartEngine()
                }
            }
            AnalysisAction.Pause -> {
                resumed = false
                engineJob?.cancel()
            }
        }
    }

    /** The current game with evaluations, for export and saving. */
    fun exportPgn(): String = Pgn.write(game(), includeEvals = true)

    private fun game() = PgnGame(current.tags, board.tree, current.result)

    private fun onBoard(intent: BoardIntent) {
        if (current.preview != null) return
        if (intent is BoardIntent.DrawArrow) {
            // Drawing the same arrow again gives it the next colour, and removes it after the last one.
            val arrow = intent.from to intent.to
            val color = current.arrows[arrow]?.plus(1) ?: 0
            mutableState.update { it.copy(arrows = if (color == ARROW_COLORS) it.arrows - arrow else it.arrows + (arrow to color)) }
            return
        }
        val before = board.currentId
        board.onIntent(intent)
        if (board.currentId != before) positionChanged()
    }

    private fun move(change: () -> Unit) {
        change()
        positionChanged()
    }

    private fun positionChanged() {
        mutableState.update { it.copy(preview = null, arrows = emptyMap(), engine = null) }
        persist()
        restartEngine()
    }

    private fun delete() {
        val parent = board.node.parent ?: return
        move { board.load(board.tree.deleteVariation(board.currentId), parent) }
    }

    private fun persist() {
        saved[KEPT_PGN] = exportPgn()
        saved["path"] = board.uciMoves.joinToString(" ")
        saved["gameId"] = current.gameId
        saved["flipped"] = current.flipped
        saved["engineOn"] = current.engineOn
        saved["review"] = current.review?.let { Json.encodeToString(GameReview.serializer(), it) }
    }

    private fun setEngine(on: Boolean) {
        mutableState.update { it.copy(engineOn = on, engine = null, preview = null) }
        saved["engineOn"] = on
        restartEngine()
    }

    private fun restartEngine() {
        engineJob?.cancel()
        // The engine runs one search at a time: a review has priority.
        if (!current.engineOn || !resumed || current.reviewing != null) return
        val position = board.position
        if (Rules.legalMoves(position).isEmpty()) return
        val request = AnalysisRequest(board.tree.root.position.fen, board.uciMoves, current.multiPv, current.limit.limit)
        engineJob = viewModelScope.launch {
            try {
                engine.analyse(request).collect { info ->
                    mutableState.update { it.copy(engine = view(info, position)) }
                }
            } catch (_: EngineError) {
                mutableState.update { it.copy(engineOn = false, engine = null) }
                message(AnalysisMessage.ENGINE_ERROR)
            }
        }
    }

    private fun preview(line: Int, index: Int) {
        val moves = current.engine?.lines?.getOrNull(line)?.moves?.take(index + 1) ?: return
        var position = board.position
        for (step in moves) position = Rules.play(position, step.move)
        mutableState.update { it.copy(preview = moves.lastOrNull()?.let { last -> Preview(position, last.move) }) }
    }

    private suspend fun loadPgn(text: String) {
        val parsed = withContext(dispatchers.default) {
            Pgn.parseAll(text).filter { it.tree.root.children.isNotEmpty() || it.tags.containsKey("FEN") }
        }
        when (parsed.size) {
            0 -> message(AnalysisMessage.INVALID_PGN)
            1 -> load(parsed.single())
            else -> mutableState.update { it.copy(chooser = parsed) }
        }
    }

    private fun loadFen(text: String) {
        when (val parsed = Rules.fromFen(text.trim())) {
            is FenResult.Ok -> load(PgnGame(tree = GameTree.start(parsed.position)))
            FenResult.Malformed -> message(AnalysisMessage.INVALID_FEN)
            is FenResult.Illegal -> message(if (parsed.errors.isEmpty()) AnalysisMessage.INVALID_FEN else AnalysisMessage.ILLEGAL_FEN)
        }
    }

    private fun load(game: PgnGame, gameId: String? = null, review: GameReview? = null) {
        reviewJob?.cancel()
        board.load(game.tree)
        mutableState.update {
            it.copy(
                tags = game.tags,
                result = game.result,
                gameId = gameId,
                review = null,
                reviewLine = emptyList(),
                reviewing = null,
                chooser = emptyList(),
            )
        }
        if (review != null && review.plies.size == mainLine().size) annotate(review)
        positionChanged()
    }

    /** The moves of the main line, root excluded. */
    private fun mainLine() = board.tree.mainLine().drop(1).map { it.id }

    private fun review() {
        if (current.reviewing != null || mainLine().isEmpty()) return
        engineJob?.cancel()
        val line = mainLine()
        val game = game()
        mutableState.update { it.copy(reviewing = 0 to line.size, engine = null, preview = null) }
        reviewJob = viewModelScope.launch {
            try {
                reviews.review(game, appSettings.engine.reviewTimePerMoveMs, appSettings.review).collect { progress ->
                    when (progress) {
                        is ReviewProgress.Running -> mutableState.update { it.copy(reviewing = progress.done to progress.total) }
                        is ReviewProgress.Completed -> {
                            mutableState.update { it.copy(reviewing = null) }
                            // The line may have been edited while the review ran.
                            if (mainLine() == line) {
                                annotate(progress.review)
                                persist()
                                if (current.gameId != null) save()
                            }
                        }
                    }
                }
            } catch (_: EngineError) {
                mutableState.update { it.copy(reviewing = null) }
                message(AnalysisMessage.ENGINE_ERROR)
            }
            restartEngine()
        }
    }

    /** Puts the evaluations and symbols of [review] on the main line. */
    private fun annotate(review: GameReview) {
        val line = mainLine()
        var tree = board.tree
        review.plies.forEach { ply ->
            val id = line.getOrNull(ply.ply - 1) ?: return@forEach
            val nag = when (ply.classification) {
                MoveClassification.BLUNDER -> 4
                MoveClassification.MISTAKE -> 2
                MoveClassification.INACCURACY -> 6
                MoveClassification.BEST, MoveClassification.NONE -> null
            }
            tree = tree.update(id) { it.copy(eval = ply.eval, nags = it.nags - REVIEW_NAGS + listOfNotNull(nag)) }
        }
        board.load(tree, board.currentId)
        mutableState.update { it.copy(review = review, reviewLine = line) }
    }

    /** Inserts or updates the library entry of this game. */
    private suspend fun save() {
        val existing = current.gameId?.let { games.get(GameId(it)) }
        val id = existing?.id ?: GameId(UUID.randomUUID().toString())
        val review = current.review?.takeIf { current.reviewLine == mainLine() }
        games.save(
            SavedGame(
                id = id,
                pgn = exportPgn(),
                white = existing?.white ?: current.tags["White"] ?: "?",
                black = existing?.black ?: current.tags["Black"] ?: "?",
                result = current.result,
                source = existing?.source ?: GameSource.IMPORT,
                openingName = existing?.openingName ?: current.tags["Opening"],
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                reviewJson = review?.let { Json.encodeToString(GameReview.serializer(), it) },
            ),
        )
        mutableState.update { it.copy(gameId = id.value) }
        saved["gameId"] = id.value
    }

    private fun message(message: AnalysisMessage) {
        messageChannel.trySend(message)
    }

    private fun view(info: AnalysisInfo, position: Position): EngineView {
        val sign = if (position.sideToMove == Side.WHITE) 1 else -1
        val lines = info.lines.map { line ->
            val score = when (val s = line.score) {
                is EngineScore.Cp -> EngineScore.Cp(s.value * sign)
                is EngineScore.Mate -> EngineScore.Mate(s.moves * sign)
            }
            EngineLine(score, sanLine(position, line.moves.take(LINE_LENGTH)))
        }
        return EngineView(info.depth, info.nps, lines)
    }

    /** The UCI moves as "12. Nf3", stopping at the first one that is not legal. */
    private fun sanLine(start: Position, moves: List<String>): List<LineMove> {
        var position = start
        val out = mutableListOf<LineMove>()
        for (uci in moves) {
            val move = Move.parse(uci)?.takeIf { it in Rules.legalMoves(position) } ?: break
            val number = when {
                position.sideToMove == Side.WHITE -> "${position.fullmoveNumber}. "
                out.isEmpty() -> "${position.fullmoveNumber}… "
                else -> ""
            }
            out += LineMove(move, number + Rules.san(position, move))
            position = Rules.play(position, move)
        }
        return out
    }

    private fun decodeReview(json: String): GameReview? = runCatching { Json.decodeFromString(GameReview.serializer(), json) }.getOrNull()

    private companion object {
        const val LINE_LENGTH = 10
        const val KEPT_PGN = "keptPgn"
        val REVIEW_NAGS = setOf(2, 4, 6)
    }
}
