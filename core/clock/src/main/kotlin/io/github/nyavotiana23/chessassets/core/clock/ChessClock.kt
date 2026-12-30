@file:Suppress("UnusedParameter", "UnusedPrivateProperty")

package io.github.nyavotiana23.chessassets.core.clock

import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.time.Duration
import kotlinx.coroutines.flow.StateFlow

/**
 * The clock state machine (ARCHITECTURE §6.2). Times are derived from timestamps of [time], never
 * accumulated from ticks. Press debouncing (PRD F1.13) is part of this class.
 *
 * @param restored a saved state; it is restored paused.
 */
class ChessClock(private val control: TimeControl, private val time: TimeSource, restored: ClockState? = null) {
    val state: StateFlow<ClockState> get() = TODO("wave 2")

    /** Starts [side]'s clock. Does nothing once started. */
    fun start(side: Side = Side.WHITE): Unit = TODO("wave 2")

    /**
     * [side] presses its button: ends its turn and starts the opponent. Ignored when it is not [side]'s turn.
     * Before the start, it starts the opponent's clock.
     */
    fun press(side: Side): Unit = TODO("wave 2")

    fun pause(): Unit = TODO("wave 2")

    fun resume(): Unit = TODO("wave 2")

    /** Back to the initial state. */
    fun reset(): Unit = TODO("wave 2")

    /** Exchanges the two sides' time controls and clocks; only while not running. */
    fun swapSides(): Unit = TODO("wave 2")

    /** Arbiter correction while paused (PRD F1.7). Clears a flag when [remaining] is positive. */
    fun adjust(side: Side, remaining: Duration, moves: Int): Unit = TODO("wave 2")

    /** Recomputes [state] from the time source and detects flag fall. Call it every frame. */
    fun refresh(): ClockState = TODO("wave 2")
}
