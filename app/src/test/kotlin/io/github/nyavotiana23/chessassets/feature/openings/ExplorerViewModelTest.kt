package io.github.nyavotiana23.chessassets.feature.openings

import androidx.lifecycle.SavedStateHandle
import io.github.nyavotiana23.chessassets.core.chess.AnalysisInfo
import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.BookMove
import io.github.nyavotiana23.chessassets.core.chess.BookPosition
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.EngineMove
import io.github.nyavotiana23.chessassets.core.chess.EngineOptions
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Opening
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.PositionKey
import io.github.nyavotiana23.chessassets.core.chess.PvLine
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.SearchRequest
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private fun move(uci: String) = requireNotNull(Move.parse(uci))

private val e4 = Rules.play(Position.START, move("e2e4"))

/** The book knows 1. e4 and names the position after it. */
private object FakeBook : OpeningBook {
    override suspend fun moves(key: Long) = if (key == PositionKey.of(Position.START)) listOf(BookMove("e2e4", 0, 0, 0, 0)) else emptyList()

    override suspend fun position(key: Long) =
        if (key == PositionKey.of(e4)) BookPosition("B00", "King's Pawn", EngineScore.Cp(30), null) else null

    override suspend fun search(text: String) = emptyList<Opening>()

    override suspend fun family(ecoLetter: Char) = emptyList<Opening>()
}

private class FakeRepertoire : RepertoireRepository {
    val flow = MutableStateFlow(emptyList<RepertoireEntry>())

    override fun observeAll() = flow

    override suspend fun save(entry: RepertoireEntry) = flow.update { it + entry }

    override suspend fun delete(fen: String) = flow.update { list -> list.filterNot { it.fen == fen } }
}

private object FakeEngine : ChessEngine {
    override fun analyse(request: AnalysisRequest) = flowOf(AnalysisInfo(10, 0, 0, listOf(PvLine(1, EngineScore.Cp(50), emptyList()))))

    override suspend fun bestMove(request: SearchRequest) = EngineMove("e2e4")

    override suspend fun configure(options: EngineOptions) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class ExplorerViewModelTest {
    private val repertoire = FakeRepertoire()
    private val dispatchers = object : DispatcherProvider {
        override val main = Dispatchers.Unconfined
        override val io = Dispatchers.Unconfined
        override val default = Dispatchers.Unconfined
    }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(pgn: String? = null) = ExplorerViewModel(
        SavedStateHandle(mapOf("pgn" to pgn)),
        FakeBook,
        { mapOf("e2e4" to 12) },
        repertoire,
        FakeEngine,
        dispatchers,
    )

    @Test
    fun playingAMoveNamesThePathAndLeavesTheBook() {
        val viewModel = viewModel()
        val row = viewModel.state.value.rows.single()
        assertEquals("e4" to 12, row.san to row.lines)
        assertEquals("+0.3", row.eval)
        assertNull(viewModel.state.value.name)

        viewModel.onAction(ExplorerAction.Board(BoardIntent.MovePiece(move("e2e4"))))
        assertEquals("King's Pawn", viewModel.state.value.name)
        assertTrue(viewModel.state.value.outOfBook)

        // An unnamed position keeps the name of the deepest named one before it.
        viewModel.onAction(ExplorerAction.Board(BoardIntent.MovePiece(move("e7e5"))))
        assertEquals("King's Pawn", viewModel.state.value.name)
        assertTrue("1. e4 e5" in requireNotNull(viewModel.pgn()))

        viewModel.onAction(ExplorerAction.Start)
        assertNull(viewModel.state.value.name)
        assertFalse(viewModel.state.value.outOfBook)
        assertNull(viewModel.pgn())
    }

    @Test
    fun opensALineSavesItAndEvaluatesFromWhite() {
        val viewModel = viewModel("1. e4")
        assertEquals(e4, viewModel.state.value.board.position)

        viewModel.onAction(ExplorerAction.ToggleSaved)
        assertTrue(viewModel.state.value.saved)
        assertEquals("King's Pawn", repertoire.flow.value.single().label)
        viewModel.onAction(ExplorerAction.ToggleSaved)
        assertFalse(viewModel.state.value.saved)

        // Black to move: the engine's +0.5 for Black is -0.5 for White.
        viewModel.onAction(ExplorerAction.ToggleEngine)
        assertEquals("−0.5", viewModel.state.value.engineEval)
        viewModel.onAction(ExplorerAction.Visible(false))
        assertNull(viewModel.state.value.engineEval)
    }
}
