package io.github.nyavotiana23.chessassets.feature

import androidx.lifecycle.SavedStateHandle
import io.github.nyavotiana23.chessassets.core.chess.BotPlayer
import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.GameOutcome
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.SearchLimit
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlPresets
import io.github.nyavotiana23.chessassets.core.clock.TimeSource
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.bot.BotAction
import io.github.nyavotiana23.chessassets.feature.bot.BotSetup
import io.github.nyavotiana23.chessassets.feature.bot.BotViewModel
import io.github.nyavotiana23.chessassets.feature.bot.ColorChoice
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class BotViewModelTest : ViewModelTest() {
    private val engine = FakeEngine(replies = arrayOf("e7e5", "b8c6"))
    private val games = FakeGames()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = BotViewModel(
        BotPlayer(engine),
        games,
        FakeSettings(),
        FakeTimeControls(),
        TimeSource { main.scheduler.currentTime * 1_000_000 },
        saved,
    )

    private fun BotViewModel.move(uci: String) = onAction(BotAction.Board(BoardIntent.MovePiece(requireNotNull(Move.parse(uci)))))

    private fun BotViewModel.start(color: ColorChoice, control: TimeControl? = null) {
        onAction(BotAction.ChangeSetup(BotSetup(color, control)))
        onAction(BotAction.Start("You"))
    }

    @Test
    fun `the bot replies and the game is saved`() = runTest(main) {
        val vm = viewModel()
        vm.start(ColorChoice.WHITE)
        vm.move("e2e4")
        advanceTimeBy(1_000)
        assertEquals(listOf("e2e4", "e7e5"), vm.board.uciMoves)
        assertEquals(SearchLimit.MoveTime(2_000), engine.searches.single().limit)
        assertEquals(GameSource.BOT, games.games.value.single().source)
    }

    @Test
    fun `takeback removes the reply and the user move`() = runTest(main) {
        val vm = viewModel()
        vm.start(ColorChoice.WHITE)
        vm.move("e2e4")
        advanceTimeBy(1_000)
        vm.onAction(BotAction.Takeback)
        assertEquals(emptyList(), vm.board.uciMoves)
        assertEquals(emptyList(), games.games.value)
    }

    @Test
    fun `takeback while the bot thinks cancels the reply and keeps the user on the clock`() = runTest(main) {
        val vm = viewModel()
        vm.start(ColorChoice.WHITE, TimeControlPresets.byId("3+2")?.control)
        vm.move("e2e4")
        vm.onAction(BotAction.Takeback)
        advanceTimeBy(1_000)
        assertEquals(emptyList(), vm.board.uciMoves)
        assertEquals(Side.WHITE, vm.state.value.clock?.active)
    }

    @Test
    fun `an instant reply still switches the clock`() = runTest(main) {
        val vm = viewModel()
        vm.start(ColorChoice.WHITE, TimeControlPresets.byId("3+2")?.control)
        advanceTimeBy(1_000)
        vm.move("e2e4")
        advanceTimeBy(1_000)
        assertEquals(Side.WHITE, vm.state.value.clock?.active)
        assertIs<SearchLimit.Clock>(engine.searches.single().limit)
    }

    @Test
    fun `the bot declines a draw when it is better`() = runTest(main) {
        val vm = viewModel()
        vm.start(ColorChoice.WHITE)
        // White to move: -1.00 for White is +1.00 for the bot.
        engine.score = EngineScore.Cp(-100)
        vm.onAction(BotAction.OfferDraw)
        assertNull(vm.state.value.outcome)
        engine.score = EngineScore.Cp(0)
        vm.onAction(BotAction.OfferDraw)
        assertEquals(GameOutcome.Draw(DrawReason.AGREEMENT), vm.state.value.outcome)
    }

    @Test
    fun `the game survives process death`() = runTest(main) {
        val saved = SavedStateHandle()
        val first = viewModel(saved)
        first.start(ColorChoice.BLACK)
        advanceTimeBy(1_000)
        val restored = viewModel(saved)
        advanceTimeBy(1_000)
        assertEquals(first.board.uciMoves, restored.board.uciMoves)
        assertEquals(Side.BLACK, restored.state.value.userSide)
    }

    @Test
    fun `leaving the app pauses the clock until the user resumes`() = runTest(main) {
        val saved = SavedStateHandle()
        val left = viewModel(saved)
        left.start(ColorChoice.WHITE, TimeControlPresets.byId("3+2")?.control)
        left.move("e2e4")
        left.onAction(BotAction.Background)
        val restored = viewModel(saved)
        advanceTimeBy(600_000)
        assertTrue(restored.state.value.paused)
        assertNull(restored.state.value.outcome)
        assertEquals(listOf("e2e4"), restored.board.uciMoves)

        restored.onAction(BotAction.PauseResume)
        advanceTimeBy(1_000)
        assertEquals(2, restored.board.uciMoves.size)
    }

    @Test
    fun `an unfinished library game goes on`() = runTest(main) {
        val first = viewModel()
        first.start(ColorChoice.WHITE)
        first.move("e2e4")
        advanceTimeBy(1_000)
        val again = viewModel(SavedStateHandle(mapOf("gameId" to games.games.value.single().id.value)))
        assertEquals(listOf("e2e4", "e7e5"), again.board.uciMoves)
        assertEquals(Side.WHITE, again.state.value.userSide)
    }
}
