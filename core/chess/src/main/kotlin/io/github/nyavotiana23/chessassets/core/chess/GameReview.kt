package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.ReviewThresholds
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.exp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.lastOrNull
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
    private data class Evaluation(val score: EngineScore, val bestMove: String?)

    /** Cancelling the collection cancels the review. Fails with [EngineError]. */
    fun review(game: PgnGame, timePerMoveMs: Long, thresholds: ReviewThresholds): Flow<ReviewProgress> = flow {
        val line = game.tree.mainLine()
        val start = line.first().position
        val moves = line.drop(1).map { requireNotNull(it.move).uci }
        val plies = mutableListOf<ReviewedPly>()
        emit(ReviewProgress.Running(0, moves.size))
        var before = evaluate(line, 0, moves, timePerMoveMs)
        for (ply in 1 until line.size) {
            val after = evaluate(line, ply, moves, timePerMoveMs)
            val mover = line[ply - 1].position.sideToMove
            val sign = if (mover == Side.WHITE) 1 else -1
            val drop = sign * (WinChances.of(before.score) - WinChances.of(after.score))
            val classification = when {
                moves[ply - 1] == before.bestMove -> MoveClassification.BEST
                drop >= thresholds.blunder -> MoveClassification.BLUNDER
                drop >= thresholds.mistake -> MoveClassification.MISTAKE
                drop >= thresholds.inaccuracy -> MoveClassification.INACCURACY
                else -> MoveClassification.NONE
            }
            val reviewed = ReviewedPly(ply, after.score, before.bestMove, classification)
            plies += reviewed
            emit(ReviewProgress.Running(ply, moves.size, reviewed))
            before = after
        }
        emit(ReviewProgress.Completed(GameReview(plies, start.sideToMove)))
    }

    /** Evaluation of position [index] of [line], from White's point of view. Finished positions skip the engine. */
    private suspend fun evaluate(line: List<GameNode>, index: Int, moves: List<String>, timeMs: Long): Evaluation {
        val position = line[index].position
        val sign = if (position.sideToMove == Side.WHITE) 1 else -1
        if (Rules.legalMoves(position).isEmpty()) {
            // ponytail: a delivered mate is stored as Mate(±1), since Mate(0) has no sign.
            val score = if (Rules.isCheck(position)) EngineScore.Mate(-sign) else EngineScore.Cp(0)
            return Evaluation(score, null)
        }
        val request = AnalysisRequest(line.first().position.fen, moves.take(index), limit = SearchLimit.MoveTime(timeMs))
        val best = engine.analyse(request).filter { it.lines.isNotEmpty() }.lastOrNull()?.lines?.first()
            ?: throw EngineError.Crashed("the engine returned no evaluation")
        val score = when (val s = best.score) {
            is EngineScore.Cp -> EngineScore.Cp(s.value * sign)
            is EngineScore.Mate -> EngineScore.Mate(s.moves * sign)
        }
        return Evaluation(score, best.moves.firstOrNull())
    }
}
