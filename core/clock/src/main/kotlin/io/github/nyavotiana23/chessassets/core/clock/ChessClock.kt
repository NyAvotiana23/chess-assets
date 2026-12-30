package io.github.nyavotiana23.chessassets.core.clock

import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The clock state machine (ARCHITECTURE §6.2). Times are derived from timestamps of [time], never
 * accumulated from ticks. Press debouncing (PRD F1.13) is part of this class.
 * Confined to one thread (the UI thread).
 *
 * @param restored a saved [state]; it is restored paused. Pass the same [control] it was saved with.
 */
class ChessClock(private val control: TimeControl, private val time: TimeSource, restored: ClockState? = null) {
    /**
     * The state at the start of the current turn: a side's `remaining` here is its time before the turn,
     * `turnElapsed` what the turn used before [since]. [view] derives what is displayed.
     */
    private var base = initial(swapped = false)
    private var since = 0L
    private var lastPress: Long? = null
    private val mutableState: MutableStateFlow<ClockState>

    init {
        if (restored != null) base = restore(restored)
        mutableState = MutableStateFlow(view(time.nanoTime()))
    }

    /** The last published state; while running it is updated by [refresh]. */
    val state: StateFlow<ClockState> = mutableState.asStateFlow()

    /** Starts [side]'s clock. Does nothing once started. */
    fun start(side: Side = Side.WHITE) {
        if (base.active != null) return
        since = time.nanoTime()
        base = base.copy(active = side, running = true, paused = false)
        publish(since)
    }

    /**
     * [side] presses its button: ends its turn and starts the opponent. Ignored when it is not [side]'s turn.
     * Before the start, it starts the opponent's clock.
     */
    fun press(side: Side) {
        refresh()
        val now = time.nanoTime()
        val previous = lastPress
        if (previous != null && (now - previous).nanoseconds < DEBOUNCE) return
        if (base.active == null) {
            lastPress = now
            start(side.opposite)
            return
        }
        if (!base.running || base.active != side) return
        lastPress = now
        base = endTurn(side, now)
        since = now
        publish(now)
    }

    fun pause() {
        refresh()
        if (!base.running) return
        val now = time.nanoTime()
        base = base.copy(running = false, paused = true, turnElapsed = elapsed(now))
        publish(now)
    }

    fun resume() {
        if (!base.paused || base.flagged != null) return
        since = time.nanoTime()
        base = base.copy(running = true, paused = false)
        publish(since)
    }

    /** Back to the initial state (keeps swapped sides). */
    fun reset() {
        base = initial(base.swapped)
        lastPress = null
        publish(time.nanoTime())
    }

    /** Exchanges the two sides' time controls and clocks; only while not running. */
    fun swapSides() {
        if (base.running) return
        base = base.copy(
            white = base.black,
            black = base.white,
            active = base.active?.opposite,
            flagged = base.flagged?.opposite,
            swapped = !base.swapped,
        )
        publish(time.nanoTime())
    }

    /** Arbiter correction while not running (PRD F1.7). Clears a flag when [remaining] is positive. */
    fun adjust(side: Side, remaining: Duration, moves: Int) {
        require(!remaining.isNegative() && moves >= 0) { "remaining and moves must not be negative" }
        if (base.running) return
        val clock = base[side].copy(moves = moves, periodIndex = periodIndexAfter(periods(side), moves))
        base = base.with(side, clock)
        if (base.flagged == side && remaining.isPositive()) base = base.copy(flagged = null, paused = true)
        base = withRemaining(base, side, remaining)
        publish(time.nanoTime())
    }

    /** Recomputes [state] from the time source and detects flag fall. Call it every frame. */
    fun refresh(): ClockState {
        val now = time.nanoTime()
        val side = base.active
        if (base.running && side != null) {
            val limit = base[side].remaining + delayOf(base, side)
            if (elapsed(now) >= limit) {
                base = base.copy(running = false, flagged = side, turnElapsed = limit)
            }
        }
        publish(now)
        return mutableState.value
    }

    private fun publish(now: Long) {
        mutableState.value = view(now)
    }

    private fun elapsed(now: Long): Duration = base.turnElapsed + if (base.running) (now - since).nanoseconds else Duration.ZERO

    /** [base] with the running turn applied. */
    private fun view(now: Long): ClockState {
        val side = base.active ?: return base
        val used = elapsed(now)
        val delay = delayOf(base, side)
        val mover = base[side]
        var shown = base.copy(turnElapsed = used).with(
            side,
            mover.copy(
                remaining = (mover.remaining - charged(used, delay)).coerceAtLeast(Duration.ZERO),
                delayRemaining = (delay - used).coerceAtLeast(Duration.ZERO),
            ),
        )
        if (mode(base, side) == TimeControlMode.Hourglass) {
            val other = base[side.opposite]
            shown = shown.with(side.opposite, other.copy(remaining = other.remaining + used))
        }
        return shown
    }

    /** Sets `remaining` of [side] in [state] so that the displayed value is [shown]. */
    private fun withRemaining(state: ClockState, side: Side, shown: Duration): ClockState {
        val active = state.active
        val bank = when {
            active == side -> shown + charged(state.turnElapsed, delayOf(state, side))
            active != null && mode(state, active) == TimeControlMode.Hourglass -> shown - state.turnElapsed
            else -> shown
        }
        return state.with(side, state[side].copy(remaining = bank, delayRemaining = Duration.ZERO))
    }

    private fun endTurn(side: Side, now: Long): ClockState {
        val used = elapsed(now)
        val mode = mode(base, side)
        val mover = base[side]
        val moves = mover.moves + 1
        var remaining = mover.remaining - charged(used, delayOf(base, side))
        var periodIndex = mover.periodIndex
        when (mode) {
            is TimeControlMode.Fischer -> remaining += mode.increment
            is TimeControlMode.Bronstein -> remaining += minOf(used, mode.delay)
            else -> Unit
        }
        val periods = periods(side)
        if (completesPeriod(periods, moves)) {
            periodIndex = periodIndexAfter(periods, moves)
            remaining += periods[periodIndex].base
        }
        var next = base.copy(active = side.opposite, turnElapsed = Duration.ZERO)
            .with(side, mover.copy(remaining = remaining, moves = moves, periodIndex = periodIndex, delayRemaining = Duration.ZERO))
        if (mode == TimeControlMode.Hourglass) {
            val other = next[side.opposite]
            next = next.with(side.opposite, other.copy(remaining = other.remaining + used))
        }
        return next
    }

    private fun periods(side: Side, swapped: Boolean = base.swapped): List<Period> =
        if ((side == Side.WHITE) != swapped) control.white else control.black

    private fun mode(state: ClockState, side: Side): TimeControlMode {
        val periods = periods(side, state.swapped)
        return periods[state[side].periodIndex.coerceIn(periods.indices)].mode
    }

    private fun delayOf(state: ClockState, side: Side): Duration =
        (mode(state, side) as? TimeControlMode.SimpleDelay)?.delay ?: Duration.ZERO

    private fun initial(swapped: Boolean): ClockState {
        fun clock(side: Side): SideClock {
            val first = periods(side, swapped).first()
            val mode = first.mode
            // "0+2" style controls start with one increment, otherwise the flag would fall at once.
            val start = if (first.base == Duration.ZERO && mode is TimeControlMode.Fischer) mode.increment else first.base
            return SideClock(remaining = start)
        }
        return ClockState(clock(Side.WHITE), clock(Side.BLACK), swapped = swapped)
    }

    private fun restore(saved: ClockState): ClockState {
        var state = saved.copy(running = false, paused = saved.active != null && saved.flagged == null)
        Side.entries.forEach { side ->
            val periods = periods(side, saved.swapped)
            state = state.with(side, state[side].copy(periodIndex = state[side].periodIndex.coerceIn(periods.indices)))
        }
        Side.entries.forEach { state = withRemaining(state, it, saved[it].remaining) }
        return state
    }

    private companion object {
        val DEBOUNCE = 150.milliseconds

        fun charged(used: Duration, delay: Duration): Duration = (used - delay).coerceAtLeast(Duration.ZERO)

        /** A last period with a move count repeats ("40 moves in 2 h, again and again"). */
        fun completesPeriod(periods: List<Period>, moves: Int): Boolean {
            var end = 0
            for (period in periods) {
                end += period.moves ?: return false
                if (moves <= end) return moves == end
            }
            return (moves - end) % checkNotNull(periods.last().moves) == 0
        }

        fun periodIndexAfter(periods: List<Period>, moves: Int): Int {
            var end = 0
            periods.forEachIndexed { index, period ->
                end += period.moves ?: return index
                if (moves < end) return index
            }
            return periods.lastIndex
        }
    }
}
