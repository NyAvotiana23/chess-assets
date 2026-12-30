@file:Suppress("UnusedParameter", "UnusedPrivateProperty")

package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.ReviewThresholds
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.exp
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
enum class MoveClassification(val symbol: String) {
    /** The engine's own choice. */
    BEST("★"),
    INACCURACY("?!"),
    MISTAKE("?"),
    BLUNDER("??"),
    NONE(""),
}

/** [ply] is 1 for the first move of the game. [eval] is the position after the move, White's point of view. */
@Serializable
data class ReviewedPly(
    val ply: Int,
    val eval: EngineScore,
    /** The engine's choice in the position before the move. */
    val bestMoveUci: String?,
    val classification: MoveClassification,
)

/** The result of a review, saved with the game as JSON. */
@Serializable
data class GameReview(val plies: List<ReviewedPly>, val firstMover: Side = Side.WHITE) {
    fun count(side: Side, classification: MoveClassification): Int = plies.count {
        it.classification == classification && (if (it.ply % 2 == 1) firstMover else firstMover.opposite) == side
    }
}

sealed interface ReviewProgress {
    data class Running(val done: Int, val total: Int, val latest: ReviewedPly? = null) : ReviewProgress

    data class Completed(val review: GameReview) : ReviewProgress
}

object WinChances {
    /** Winning chances in percent for a centipawn score (PRD F6.4). */
    fun of(cp: Int): Double = 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)

    /** Same scale for any engine score; a mate counts as 100 or 0. */
    fun of(score: EngineScore): Double = when (score) {
        is EngineScore.Cp -> of(score.value)
        is EngineScore.Mate -> if (score.moves > 0) 100.0 else 0.0
    }
}

/** Evaluates every position of a game's main line and classifies the moves (PRD F6.4, F6.5). */
class GameReviewService(private val engine: ChessEngine) {
    /** Cancelling the collection cancels the review. */
    fun review(game: PgnGame, timePerMoveMs: Long, thresholds: ReviewThresholds): Flow<ReviewProgress> = TODO("wave 2")
}
