package io.github.nyavotiana23.chessassets.feature.clock

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.nyavotiana23.chessassets.core.clock.Period
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlMode
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.local.FakeSettings
import io.github.nyavotiana23.chessassets.feature.local.FakeTime
import io.github.nyavotiana23.chessassets.feature.local.FakeTimeControls
import io.github.nyavotiana23.chessassets.feature.local.unusedTournamentService
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import io.github.nyavotiana23.chessassets.ui.game.formatClock
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private class MemoryStore : ClockStore {
    val values = mutableMapOf<String, String>()

    override fun load(key: String) = values[key]

    override fun save(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ClockViewModelTest {
    private val time = FakeTime()
    private val store = MemoryStore()
    private val control = TimeControl("1+2", listOf(Period(null, 1.minutes, TimeControlMode.Fischer(2.seconds))))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = ClockViewModel(SavedStateHandle(), FakeSettings(), FakeTimeControls(), time, store, unusedTournamentService())

    @Test
    fun `starts, presses and pauses`() {
        val vm = viewModel()
        assertEquals(ClockView.PICKER, vm.state.value.view)
        vm.onAction(ClockAction.Select(control))
        vm.onAction(ClockAction.Press(Side.BLACK))
        time.advance(10.seconds)
        vm.onAction(ClockAction.Press(Side.WHITE))
        val clock = requireNotNull(vm.state.value.clock)
        assertEquals(52.seconds, clock.white.remaining)
        assertEquals(1, clock.white.moves)
        time.advance(3.seconds)
        vm.onAction(ClockAction.PauseResume)
        time.advance(30.seconds)
        vm.onAction(ClockAction.Tick)
        assertEquals(57.seconds, requireNotNull(vm.state.value.clock).black.remaining)
    }

    @Test
    fun `flag stops the clock and warns once`() = runTest {
        val vm = viewModel()
        vm.onAction(ClockAction.Select(control))
        vm.effects.test {
            vm.onAction(ClockAction.Press(Side.BLACK))
            assertEquals(ClockEffect.Feedback(FeedbackEvent.CLOCK_PRESS), awaitItem())
            time.advance(55.seconds)
            vm.onAction(ClockAction.Tick)
            assertEquals(ClockEffect.Feedback(FeedbackEvent.LOW_TIME), awaitItem())
            time.advance(10.seconds)
            vm.onAction(ClockAction.Tick)
            vm.onAction(ClockAction.Tick)
            assertEquals(ClockEffect.Feedback(FeedbackEvent.FLAG), awaitItem())
            expectNoEvents()
        }
        assertEquals(Side.WHITE, requireNotNull(vm.state.value.clock).flagged)
    }

    @Test
    fun `a new view model restores the clock paused`() {
        val first = viewModel()
        first.onAction(ClockAction.Select(control))
        first.onAction(ClockAction.Press(Side.BLACK))
        time.advance(20.seconds)
        first.onAction(ClockAction.Background)

        time.advance(5.minutes)
        val restored = requireNotNull(viewModel().state.value.clock)
        assertTrue(restored.paused)
        assertFalse(restored.running)
        assertNull(restored.flagged)
        assertEquals(40.seconds, restored.white.remaining)
    }

    @Test
    fun `arbiter correction and formatting`() {
        val vm = viewModel()
        vm.onAction(ClockAction.Select(control))
        vm.onAction(ClockAction.Adjust(Side.BLACK, 90.minutes, 3))
        val black = requireNotNull(vm.state.value.clock).black
        assertEquals("1:30:00", formatClock(black.remaining, tenths = false))
        assertEquals("0:09.5", formatClock(9_401.milliseconds, tenths = true))
    }
}
