package io.github.nyavotiana23.chessassets.core.clock

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Stores a [Duration] as whole milliseconds. */
object DurationAsMillis : KSerializer<Duration> {
    override val descriptor = PrimitiveSerialDescriptor("DurationAsMillis", PrimitiveKind.LONG)

    override fun serialize(encoder: Encoder, value: Duration) = encoder.encodeLong(value.inWholeMilliseconds)

    override fun deserialize(decoder: Decoder): Duration = decoder.decodeLong().milliseconds
}

@Serializable
sealed interface TimeControlMode {
    @Serializable
    @SerialName("sudden_death")
    data object SuddenDeath : TimeControlMode

    @Serializable
    @SerialName("fischer")
    data class Fischer(@Serializable(DurationAsMillis::class) val increment: Duration) : TimeControlMode

    @Serializable
    @SerialName("bronstein")
    data class Bronstein(@Serializable(DurationAsMillis::class) val delay: Duration) : TimeControlMode

    @Serializable
    @SerialName("simple_delay")
    data class SimpleDelay(@Serializable(DurationAsMillis::class) val delay: Duration) : TimeControlMode

    @Serializable
    @SerialName("hourglass")
    data object Hourglass : TimeControlMode
}

/** [moves] null = rest of the game. */
@Serializable
data class Period(val moves: Int?, @Serializable(DurationAsMillis::class) val base: Duration, val mode: TimeControlMode) {
    init {
        require(moves == null || moves > 0) { "moves must be positive or null" }
        require(!base.isNegative()) { "base time must not be negative" }
    }
}

/** A time control; the two sides may differ (handicap games). */
@Serializable
data class TimeControl(val name: String, val white: List<Period>, val black: List<Period> = white) {
    init {
        require(white.isNotEmpty() && black.isNotEmpty()) { "at least one period per side" }
    }
}
