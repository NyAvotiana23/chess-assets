package io.github.nyavotiana23.chessassets.feature

import androidx.lifecycle.SavedStateHandle
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.GameReviewService
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.feature.analysis.AnalysisAction
import io.github.nyavotiana23.chessassets.feature.analysis.AnalysisViewModel
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class AnalysisViewModelTest : ViewModelTest() {
    private val engine = FakeEngine()
    private val games = FakeGames()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) =
        AnalysisViewModel(engine, GameReviewService(engine), games, FakeSettings(), dispatchers, saved)

    private fun AnalysisViewModel.move(uci: String) = onAction(AnalysisAction.Board(BoardIntent.MovePiece(requireNotNull(Move.parse(uci)))))

    @Test
    fun `imports a PGN and offers the choice between several games`() = runTest(main) {
        val vm = viewModel()
        vm.onAction(AnalysisAction.LoadPgn("[White \"A\"]\n\n1. e4 e5 *\n\n[White \"B\"]\n\n1. d4 *\n"))
        assertEquals(2, vm.state.value.chooser.size)
        vm.onAction(AnalysisAction.Choose(1))
        assertEquals("B", vm.state.value.tags["White"])
        vm.onAction(AnalysisAction.End)
        assertEquals(listOf("d2d4"), vm.board.uciMoves)
    }

    @Test
    fun `playing another move creates a variation that can be promoted`() = runTest(main) {
        val vm = viewModel()
        vm.onAction(AnalysisAction.LoadPgn("1. e4 *"))
        vm.move("d2d4")
        assertEquals(2, vm.board.tree.root.children.size)
        vm.onAction(AnalysisAction.Promote)
        assertEquals("d4", vm.board.tree.mainLine()[1].san)
    }

    @Test
    fun `the review writes symbols and is saved with the library game`() = runTest(main) {
        games.save(SavedGame(GameId("g"), "1. e4 e5 *", "A", "B", GameResult.DRAW, GameSource.LOCAL, createdAt = 1))
        val vm = viewModel(SavedStateHandle(mapOf("gameId" to "g")))
        // The fake scores every position +3 for the side to move, so each move loses a lot.
        engine.score = EngineScore.Cp(300)
        vm.onAction(AnalysisAction.Review)
        val review = assertNotNull(vm.state.value.review)
        assertEquals(2, review.plies.size)
        assertTrue(vm.exportPgn().contains("??"))
        assertTrue(vm.exportPgn().contains("[%eval"))
        val saved = games.games.value.single()
        assertNotNull(saved.reviewJson)
        assertEquals(GameSource.LOCAL, saved.source)

        val reopened = viewModel(SavedStateHandle(mapOf("gameId" to "g")))
        assertEquals(review, reopened.state.value.review)
    }

    @Test
    fun `the tree and the current move survive process death`() = runTest(main) {
        val saved = SavedStateHandle()
        val first = viewModel(saved)
        first.move("e2e4")
        first.move("e7e5")
        first.onAction(AnalysisAction.Back)
        assertEquals(listOf("e2e4"), viewModel(saved).board.uciMoves)
    }
}
