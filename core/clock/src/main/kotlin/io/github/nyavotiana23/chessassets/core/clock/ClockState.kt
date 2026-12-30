package io.github.nyavotiana23.chessassets.core.clock

import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.time.Duration
import kotlinx.serialization.Serializable

/** A monotonic time source. On Android it must keep counting during deep sleep (see the app's binding). */
fun interface TimeSource {
    fun nanoTime(): Long
}

@Serializable
data class SideClock(
    @Serializable(DurationAsMillis::class) val remaining: Duration,
    /** Moves completed by this side. */
    val moves: Int = 0,
    val periodIndex: Int = 0,
    /** Delay still to run before the main time counts down (simple delay), for display. */
    @Serializable(DurationAsMillis::class) val delayRemaining: Duration = Duration.ZERO,
)

/**
 * Snapshot of the clock, also persisted to restore it paused (PRD F1.15).
 * [active] is the side whose turn it is, null before the first start. [turnElapsed] is the time used by the
 * current turn; [swapped] is true after [ChessClock.swapSides].
 */
@Serializable
data class ClockState(
    val white: SideClock,
    val black: SideClock,
    val active: Side? = null,
    val running: Boolean = false,
    val paused: Boolean = false,
    val flagged: Side? = null,
    @Serializable(DurationAsMillis::class) val turnElapsed: Duration = Duration.ZERO,
    val swapped: Boolean = false,
) {
    operator fun get(side: Side): SideClock = if (side == Side.WHITE) white else black

    fun with(side: Side, clock: SideClock): ClockState = if (side == Side.WHITE) copy(white = clock) else copy(black = clock)

    /** For the low-time warning (PRD F1.8). */
    fun isLowTime(side: Side, threshold: Duration): Boolean = this[side].remaining < threshold

    /** Tenths of a second are displayed below [threshold] (PRD F1.10). */
    fun showsTenths(side: Side, threshold: Duration): Boolean = this[side].remaining < threshold
}
