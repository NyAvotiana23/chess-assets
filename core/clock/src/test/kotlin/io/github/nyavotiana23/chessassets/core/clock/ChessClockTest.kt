package io.github.nyavotiana23.chessassets.core.clock

import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.core.model.Side.BLACK
import io.github.nyavotiana23.chessassets.core.model.Side.WHITE
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class ChessClockTest {
    private class FakeTime : TimeSource {
        var now = 1_000L
        override fun nanoTime() = now

        fun advance(duration: Duration) {
            now += duration.inWholeNanoseconds
        }
    }

    private val time = FakeTime()

    private fun control(mode: TimeControlMode, base: Duration = 1.minutes, black: List<Period>? = null): TimeControl {
        val white = listOf(Period(null, base, mode))
        return TimeControl("test", white, black ?: white)
    }

    private fun clock(mode: TimeControlMode, base: Duration = 1.minutes) = ChessClock(control(mode, base), time).also { it.start() }

    private fun ChessClock.turn(side: Side, used: Duration) {
        time.advance(used)
        press(side)
    }

    private fun ChessClock.remaining(side: Side) = refresh()[side].remaining

    @Test
    fun suddenDeathOnlyChargesTheActiveSide() {
        val clock = clock(TimeControlMode.SuddenDeath)
        clock.turn(WHITE, 10.seconds)
        time.advance(3.seconds)
        assertEquals(50.seconds, clock.remaining(WHITE))
        assertEquals(57.seconds, clock.remaining(BLACK))
        assertEquals(1, clock.state.value.white.moves)
        assertEquals(BLACK, clock.state.value.active)
    }

    @Test
    fun fischerAddsTheIncrement() {
        val clock = clock(TimeControlMode.Fischer(2.seconds))
        clock.turn(WHITE, 10.seconds)
        assertEquals(52.seconds, clock.remaining(WHITE))
    }

    @Test
    fun bronsteinNeverAddsMoreThanUsed() {
        val clock = clock(TimeControlMode.Bronstein(5.seconds))
        clock.turn(WHITE, 2.seconds)
        assertEquals(1.minutes, clock.remaining(WHITE))
        clock.turn(BLACK, 12.seconds)
        assertEquals(53.seconds, clock.remaining(BLACK))
    }

    @Test
    fun simpleDelayRunsBeforeTheMainTime() {
        val clock = clock(TimeControlMode.SimpleDelay(5.seconds))
        time.advance(3.seconds)
        assertEquals(2.seconds, clock.refresh().white.delayRemaining)
        assertEquals(1.minutes, clock.remaining(WHITE))
        time.advance(4.seconds)
        assertEquals(Duration.ZERO, clock.refresh().white.delayRemaining)
        assertEquals(58.seconds, clock.remaining(WHITE))
        clock.press(WHITE)
        assertEquals(58.seconds, clock.remaining(WHITE))
    }

    @Test
    fun hourglassTransfersTimeToTheOpponent() {
        val clock = clock(TimeControlMode.Hourglass)
        time.advance(20.seconds)
        assertEquals(40.seconds, clock.remaining(WHITE))
        assertEquals(80.seconds, clock.remaining(BLACK))
        clock.press(WHITE)
        time.advance(80.seconds)
        assertEquals(BLACK, clock.refresh().flagged)
        assertEquals(2.minutes, clock.remaining(WHITE))
    }

    @Test
    fun multiPeriodAddsTheNextBaseAtTheMoveCount() {
        val control = TimeControlPresets.byId("90-40-30+30")!!.control
        val clock = ChessClock(control, time).also { it.start() }
        repeat(39) {
            clock.turn(WHITE, 1.minutes)
            clock.turn(BLACK, 1.minutes)
        }
        val before = 90.minutes - 39.minutes + (39 * 30).seconds
        assertEquals(before, clock.remaining(WHITE))
        assertEquals(0, clock.state.value.white.periodIndex)
        clock.turn(WHITE, 1.minutes)
        assertEquals(before - 1.minutes + 30.seconds + 30.minutes, clock.remaining(WHITE))
        assertEquals(1, clock.state.value.white.periodIndex)
    }

    @Test
    fun aLastPeriodWithAMoveCountRepeats() {
        val periods = listOf(Period(2, 1.minutes, TimeControlMode.SuddenDeath))
        val clock = ChessClock(TimeControl("repeat", periods), time).also { it.start() }
        repeat(4) {
            clock.turn(WHITE, 1.seconds)
            clock.turn(BLACK, 1.seconds)
        }
        assertEquals(3.minutes - 4.seconds, clock.remaining(WHITE))
    }

    @Test
    fun asymmetricControlsAndSwapSides() {
        val control = control(TimeControlMode.SuddenDeath, black = listOf(Period(null, 5.minutes, TimeControlMode.Fischer(3.seconds))))
        val clock = ChessClock(control, time)
        assertEquals(5.minutes, clock.remaining(BLACK))
        clock.swapSides()
        assertEquals(5.minutes, clock.remaining(WHITE))
        clock.start()
        clock.turn(WHITE, 1.seconds)
        assertEquals(5.minutes + 2.seconds, clock.remaining(WHITE))
        clock.pause()
        clock.reset()
        assertEquals(5.minutes, clock.remaining(WHITE))
    }

    @Test
    fun pressesAreDebouncedAndOnlyForTheRunningSide() {
        val clock = ChessClock(control(TimeControlMode.SuddenDeath), time)
        clock.press(BLACK)
        assertEquals(WHITE, clock.state.value.active)
        time.advance(100.milliseconds)
        clock.press(WHITE)
        assertEquals(WHITE, clock.state.value.active)
        time.advance(100.milliseconds)
        clock.press(BLACK)
        assertEquals(WHITE, clock.state.value.active)
        clock.press(WHITE)
        assertEquals(BLACK, clock.state.value.active)
    }

    @Test
    fun flagFreezesTheOtherSide() {
        val clock = clock(TimeControlMode.Fischer(1.seconds))
        clock.turn(WHITE, 10.seconds)
        time.advance(2.minutes)
        clock.press(BLACK) // too late
        val state = clock.refresh()
        assertEquals(BLACK, state.flagged)
        assertFalse(state.running)
        assertEquals(Duration.ZERO, state.black.remaining)
        assertEquals(0, state.black.moves)
        time.advance(1.hours)
        clock.resume()
        assertEquals(51.seconds, clock.remaining(WHITE))
    }

    @Test
    fun pauseStopsTheTimeAndAdjustCorrectsIt() {
        val clock = clock(TimeControlMode.SimpleDelay(5.seconds))
        clock.adjust(WHITE, 1.seconds, 0) // ignored while running
        time.advance(15.seconds)
        clock.pause()
        time.advance(1.hours)
        assertEquals(50.seconds, clock.remaining(WHITE))
        clock.adjust(WHITE, 30.seconds, 7)
        assertEquals(30.seconds, clock.remaining(WHITE))
        assertEquals(7, clock.state.value.white.moves)
        clock.resume()
        time.advance(1.seconds)
        assertEquals(29.seconds, clock.remaining(WHITE))
    }

    @Test
    fun adjustClearsAFlag() {
        val clock = clock(TimeControlMode.SuddenDeath)
        time.advance(2.minutes)
        clock.refresh()
        clock.adjust(WHITE, 10.seconds, 0)
        assertNull(clock.state.value.flagged)
        assertTrue(clock.state.value.paused)
        clock.resume()
        time.advance(1.seconds)
        assertEquals(9.seconds, clock.remaining(WHITE))
    }

    @Test
    fun restoreIsPausedWithTheSameTimesInEveryMode() {
        listOf(
            TimeControlMode.SuddenDeath,
            TimeControlMode.Fischer(2.seconds),
            TimeControlMode.Bronstein(5.seconds),
            TimeControlMode.SimpleDelay(5.seconds),
            TimeControlMode.Hourglass,
        ).forEach { mode ->
            val original = clock(mode)
            original.turn(WHITE, 7.seconds)
            time.advance(3.seconds)
            val saved = Json.encodeToString(ClockState.serializer(), original.refresh())
            val restored = ChessClock(control(mode), time, Json.decodeFromString(ClockState.serializer(), saved))
            assertTrue(restored.state.value.paused, "$mode")
            assertEquals(original.state.value.white, restored.state.value.white, "$mode")
            assertEquals(original.state.value.black, restored.state.value.black, "$mode")
            restored.resume()
            time.advance(4.seconds)
            listOf(original, restored).forEach { it.press(BLACK) }
            assertEquals(original.state.value.black, restored.state.value.black, "$mode")
            assertEquals(original.state.value.white, restored.state.value.white, "$mode")
        }
    }

    @Test
    fun noDriftOverOneHourOfJitteredPresses() {
        val clock = clock(TimeControlMode.SuddenDeath, 1.hours)
        val random = Random(42)
        val used = mutableMapOf(WHITE to Duration.ZERO, BLACK to Duration.ZERO)
        var side = WHITE
        var total = Duration.ZERO
        while (total < 59.minutes) {
            val think = random.nextLong(200_000_000, 9_000_000_000).let { Duration.parse("PT${it / 1e9}S") }
            time.advance(think / 2)
            clock.refresh()
            time.advance(think - think / 2)
            clock.press(side)
            used[side] = used.getValue(side) + think
            total += think
            side = side.opposite
        }
        Side.entries.forEach {
            val error = (1.hours - used.getValue(it) - clock.remaining(it)).absoluteValue
            assertTrue(error < 50.milliseconds, "drift $error")
        }
    }

    @Test
    fun thresholds() {
        val state = clock(TimeControlMode.SuddenDeath, 15.seconds).refresh()
        assertFalse(state.isLowTime(WHITE, 10.seconds))
        assertTrue(state.showsTenths(WHITE, 20.seconds))
    }
}
