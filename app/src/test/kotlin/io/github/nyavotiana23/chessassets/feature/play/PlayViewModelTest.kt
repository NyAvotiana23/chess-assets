package io.github.nyavotiana23.chessassets.feature.play

import androidx.lifecycle.SavedStateHandle
import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.GameOutcome
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.clock.Period
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlMode
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.local.FakeGames
import io.github.nyavotiana23.chessassets.feature.local.FakeSettings
import io.github.nyavotiana23.chessassets.feature.local.FakeTime
import io.github.nyavotiana23.chessassets.feature.local.FakeTimeControls
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayViewModelTest {
    private val time = FakeTime()
    private val games = FakeGames()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
        PlayViewModel(handle, FakeSettings(), games, FakeTimeControls(), time)

    private fun PlayViewModel.play(vararg moves: String) = moves.forEach {
        time.advance(1.seconds)
        onAction(PlayAction.Board(BoardIntent.MovePiece(requireNotNull(Move.parse(it)))))
    }

    @Test
    fun `mate ends the game and saves it`() {
        val vm = viewModel()
        vm.onAction(PlayAction.Start("Ana", "Bo"))
        vm.play("f2f3", "e7e5", "g2g4", "d8h4")

        assertEquals(GameOutcome.Win(Side.BLACK, WinReason.CHECKMATE), vm.state.value.ending)
        val saved = games.games.value.values.single()
        assertEquals(GameResult.BLACK_WINS, saved.result)
        assertEquals("Ana", saved.white)
        assertTrue("Qh4#" in saved.pgn)
    }

    @Test
    fun `takeback removes the last move and gives its time back`() {
        val vm = viewModel()
        val control = TimeControl("1+0", listOf(Period(null, 1.minutes, TimeControlMode.SuddenDeath)))
        vm.onAction(PlayAction.ChangeSetup(vm.state.value.setup.copy(control = control)))
        vm.onAction(PlayAction.Start("Ana", "Bo"))
        vm.play("e2e4")
        time.advance(10.seconds)
        vm.play("e7e5")
        vm.onAction(PlayAction.Takeback(Side.BLACK))

        assertEquals(1, vm.state.value.plies)
        assertEquals(Side.BLACK, vm.state.value.position.sideToMove)
        assertEquals(Side.BLACK, vm.state.value.clock?.active)
        assertEquals(1.minutes - 11.seconds, vm.state.value.clock?.black?.remaining)
    }

    @Test
    fun `threefold repetition can be claimed`() {
        val vm = viewModel()
        vm.onAction(PlayAction.Start("Ana", "Bo"))
        vm.play("g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1")
        assertNull(vm.state.value.claim)
        vm.play("f6g8")
        assertEquals(DrawReason.THREEFOLD, vm.state.value.claim)

        vm.onAction(PlayAction.ClaimDraw)
        assertEquals(GameResult.DRAW, games.games.value.values.single().result)
    }

    @Test
    fun `flag fall ends the game and the game survives a new view model`() {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        val control = TimeControl("1+0", listOf(Period(null, 1.minutes, TimeControlMode.SuddenDeath)))
        vm.onAction(PlayAction.ChangeSetup(vm.state.value.setup.copy(control = control)))
        vm.onAction(PlayAction.Start("Ana", "Bo"))
        vm.play("e2e4")
        time.advance(2.minutes)
        vm.onAction(PlayAction.Tick)
        assertEquals(GameOutcome.Win(Side.WHITE, WinReason.TIMEOUT), vm.state.value.ending)

        val restored = viewModel(handle).state.value
        assertEquals(vm.state.value.ending, restored.ending)
        assertEquals(1, restored.plies)
    }
}
