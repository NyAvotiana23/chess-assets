package io.github.nyavotiana23.chessassets.core.model

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** A score stored as an integer number of half points. No floating point for scores. */
@Serializable
@JvmInline
value class Score(val halfPoints: Int) : Comparable<Score> {
    operator fun plus(other: Score): Score = Score(halfPoints + other.halfPoints)

    operator fun minus(other: Score): Score = Score(halfPoints - other.halfPoints)

    override fun compareTo(other: Score): Int = halfPoints.compareTo(other.halfPoints)

    fun toPoints(): Double = halfPoints / 2.0

    /** "0", "½", "1", "1½", "-½". */
    fun display(): String {
        val whole = abs(halfPoints) / 2
        val half = if (abs(halfPoints) % 2 == 1) "½" else ""
        val digits = if (whole == 0 && half.isNotEmpty()) "" else whole.toString()
        return (if (halfPoints < 0) "-" else "") + digits + half
    }

    companion object {
        val ZERO = Score(0)
        val HALF = Score(1)
        val ONE = Score(2)

        /** Rounds to the nearest half point. */
        fun fromPoints(points: Double): Score = Score((points * 2).roundToInt())
    }
}

fun Iterable<Score>.total(): Score = fold(Score.ZERO, Score::plus)
