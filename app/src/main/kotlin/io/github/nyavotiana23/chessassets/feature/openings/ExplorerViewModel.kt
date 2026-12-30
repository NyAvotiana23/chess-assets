package io.github.nyavotiana23.chessassets.feature.openings

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.BookMove
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.EngineError
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.NodeId
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.Pgn
import io.github.nyavotiana23.chessassets.core.chess.PgnGame
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.PositionKey
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.data.nameForPath
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.BoardUiState
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import io.github.nyavotiana23.chessassets.ui.board.evalLabel
import io.github.nyavotiana23.chessassets.ui.board.moveEvent
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SEARCH_MILLIS = 1000L

/** A continuation of the position shown. [lines] counts the named openings through it. */
data class ContinuationRow(val move: Move, val san: String, val lines: Int, val stats: BookMove, val eval: String?)

data class ExplorerUiState(
    val board: BoardUiState = BoardUiState(),
    val tree: GameTree = GameTree.start(),
    val current: NodeId = GameTree.start().rootId,
    val eco: String? = null,
    val name: String? = null,
    val rows: List<ContinuationRow> = emptyList(),
    /** The book has answered for the position shown. */
    val loaded: Boolean = false,
    val error: Boolean = false,
    val saved: Boolean = false,
    val engineOn: Boolean = false,
    val engineEval: String? = null,
    val engineError: Boolean = false,
) {
    val outOfBook: Boolean get() = loaded && rows.isEmpty()
    val atStart: Boolean get() = current == tree.rootId
    val atEnd: Boolean get() = tree.node(current).children.isEmpty()
}

sealed interface ExplorerAction {
    data class Board(val intent: BoardIntent) : ExplorerAction

    data class Play(val move: Move) : ExplorerAction

    data class GoTo(val id: NodeId) : ExplorerAction

    data object Start : ExplorerAction

    data object Back : ExplorerAction

    data object Forward : ExplorerAction

    data object End : ExplorerAction

    data object Flip : ExplorerAction

    data object ToggleSaved : ExplorerAction

    data object ToggleEngine : ExplorerAction

    /** The screen left or came back to the foreground. */
    data class Visible(val visible: Boolean) : ExplorerAction
}

sealed interface ExplorerEffect {
    data class Sound(val event: FeedbackEvent) : ExplorerEffect
}

@HiltViewModel
class ExplorerViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val book: OpeningBook,
    private val lineCounts: LineCounts,
    private val repertoire: RepertoireRepository,
    private val engine: ChessEngine,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val controller = BoardController()
    private var orientation = Side.WHITE
    private var visible = true
    private var savedFens = emptySet<String>()
    private var bookJob: Job? = null
    private var engineJob: Job? = null

    private val mutableState = MutableStateFlow(ExplorerUiState())
    val state = mutableState.asStateFlow()

    private val effectChannel = Channel<ExplorerEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    /** The name a repertoire position was saved with, for a position the book does not name. */
    private val label: String? = savedState["label"]

    init {
        load(savedState["pgn"], savedState["fen"])
        moved()
        viewModelScope.launch {
            repertoire.observeAll().collect { entries ->
                savedFens = entries.map { it.fen }.toSet()
                mutableState.update { it.copy(saved = controller.position.fen in savedFens) }
            }
        }
    }

    fun onAction(action: ExplorerAction) {
        when (action) {
            is ExplorerAction.Board -> board(action.intent)
            is ExplorerAction.Play -> play(action.move)
            is ExplorerAction.GoTo -> navigate { goTo(action.id) }
            ExplorerAction.Start -> navigate { toStart() }
            ExplorerAction.Back -> navigate { back() }
            ExplorerAction.Forward -> navigate { forward() }
            ExplorerAction.End -> navigate { toEnd() }
            ExplorerAction.Flip -> {
                orientation = orientation.opposite
                mutableState.update { it.copy(board = controller.boardState(orientation)) }
            }
            ExplorerAction.ToggleSaved -> toggleSaved()
            ExplorerAction.ToggleEngine -> {
                mutableState.update { it.copy(engineOn = !it.engineOn) }
                search()
            }
            is ExplorerAction.Visible -> if (visible != action.visible) {
                visible = action.visible
                search()
            }
        }
    }

    /** The moves up to the position shown, as PGN; null when there are none. */
    fun pgn(): String? {
        val path = controller.tree.pathTo(controller.currentId)
        if (path.size == 1) return null
        var tree = GameTree.start(path.first().position)
        var node = tree.rootId
        path.drop(1).forEach { step ->
            val edit = tree.addMove(node, checkNotNull(step.move))
            tree = edit.tree
            node = edit.node
        }
        return Pgn.write(PgnGame(tree = tree))
    }

    private fun load(pgn: String?, fen: String?) {
        if (pgn != null) {
            Pgn.parseAll(pgn).firstOrNull()?.tree?.let { controller.load(it, it.mainLine().last().id) }
        } else {
            fen?.let(Position::parse)?.let { controller.load(GameTree.start(it)) }
        }
    }

    private fun board(intent: BoardIntent) {
        val before = controller.position
        val move = controller.onIntent(intent)
        if (move == null) {
            mutableState.update { it.copy(board = controller.boardState(orientation)) }
        } else {
            sound(before, move)
            moved()
        }
    }

    private fun play(move: Move) {
        val before = controller.position
        if (!controller.play(move)) return
        sound(before, move)
        moved()
    }

    private fun sound(before: Position, move: Move) {
        effectChannel.trySend(ExplorerEffect.Sound(moveEvent(before, move, controller.position)))
    }

    private fun navigate(go: BoardController.() -> Unit) {
        val from = controller.currentId
        controller.go()
        if (controller.currentId != from) moved()
    }

    /** Shows the new position at once, then what the book and the engine say about it. */
    private fun moved() {
        val position = controller.position
        val history = controller.history
        mutableState.update {
            it.copy(
                board = controller.boardState(orientation),
                tree = controller.tree,
                current = controller.currentId,
                rows = emptyList(),
                loaded = false,
                error = false,
                saved = position.fen in savedFens,
            )
        }
        bookJob?.cancel()
        bookJob = viewModelScope.launch {
            try {
                val (named, rows) = withContext(dispatchers.default) {
                    book.nameForPath(history.map(PositionKey::of)) to continuations(position)
                }
                val fallback = label.takeIf { history.size == 1 }
                mutableState.update { it.copy(eco = named?.eco, name = named?.name ?: fallback, rows = rows, loaded = true) }
            } catch (e: SQLiteException) {
                fail(e)
            } catch (e: IOException) {
                fail(e)
            }
        }
        search()
    }

    private fun fail(e: Exception) {
        Log.e("Openings", "cannot read the opening database", e)
        mutableState.update { it.copy(error = true) }
    }

    private suspend fun continuations(position: Position): List<ContinuationRow> {
        val key = PositionKey.of(position)
        val moves = book.moves(key)
        if (moves.isEmpty()) return emptyList()
        val lines = lineCounts.of(key)
        val legal = Rules.legalMoves(position).toSet()
        return moves.mapNotNull { stats ->
            val move = Move.parse(stats.uci)?.takeIf { it in legal } ?: return@mapNotNull null
            val eval = book.position(PositionKey.of(Rules.play(position, move)))?.eval
            ContinuationRow(move, Rules.san(position, move), lines[stats.uci] ?: 0, stats, eval?.let(::evalLabel))
        }
    }

    private fun toggleSaved() {
        val fen = controller.position.fen
        val name = mutableState.value.name
        viewModelScope.launch {
            if (fen in savedFens) {
                repertoire.delete(fen)
            } else {
                val title = name ?: controller.node.san ?: fen.substringBefore(' ')
                repertoire.save(RepertoireEntry(fen, title, System.currentTimeMillis()))
            }
        }
    }

    /** A short search of the position shown, when the evaluation is on (PRD F5.9). */
    private fun search() {
        engineJob?.cancel()
        mutableState.update { it.copy(engineEval = null, engineError = false) }
        if (!mutableState.value.engineOn || !visible || Rules.legalMoves(controller.position).isEmpty()) return
        val black = controller.position.sideToMove == Side.BLACK
        val request = AnalysisRequest(
            fen = controller.tree.root.position.fen,
            moves = controller.uciMoves,
            limit = SearchLimit.MoveTime(SEARCH_MILLIS),
        )
        engineJob = viewModelScope.launch {
            engine.analyse(request)
                .catch { e ->
                    if (e !is EngineError) throw e
                    Log.e("Openings", "engine failed", e)
                    mutableState.update { it.copy(engineError = true) }
                }
                .collect { info ->
                    val score = info.lines.firstOrNull()?.score ?: return@collect
                    // The engine scores for the side to move; show White's point of view.
                    mutableState.update { it.copy(engineEval = evalLabel(if (black) score.negated() else score)) }
                }
        }
    }

    private fun EngineScore.negated(): EngineScore = when (this) {
        is EngineScore.Cp -> EngineScore.Cp(-value)
        is EngineScore.Mate -> EngineScore.Mate(-moves)
    }
}
