package io.github.nyavotiana23.chessassets.feature.clock

import java.util.Locale
import kotlin.time.Duration

private const val NANOS_PER_TENTH = 100_000_000L
private const val NANOS_PER_SECOND = 1_000_000_000L

/**
 * "1:30:00", "4:32", or "0:09.4" when [tenths]. Rounded up, so that zero is shown only when no time is left.
 */
fun formatClock(remaining: Duration, tenths: Boolean): String {
    val unit = if (tenths) NANOS_PER_TENTH else NANOS_PER_SECOND
    val units = (remaining.inWholeNanoseconds.coerceAtLeast(0) + unit - 1) / unit
    val totalSeconds = if (tenths) units / 10 else units
    val hours = totalSeconds / 3600
    val minutes = totalSeconds / 60 % 60
    val seconds = totalSeconds % 60
    val text = if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
    return if (tenths) "$text.${units % 10}" else text
}
