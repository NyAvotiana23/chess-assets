package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.ReviewThresholds
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

/** Answers with [scores] by number of moves played (side-to-move point of view). */
private class FakeEngine(private val scores: List<EngineScore>, private val best: List<String> = emptyList()) : ChessEngine {
    override fun analyse(request: AnalysisRequest): Flow<AnalysisInfo> {
        val i = request.moves.size
        val line = PvLine(1, scores[i], listOfNotNull(best.getOrNull(i)))
        return flowOf(AnalysisInfo(1, 0, 0, emptyList()), AnalysisInfo(2, 0, 0, listOf(line)))
    }

    override suspend fun bestMove(request: SearchRequest) = EngineMove(best.first())

    override suspend fun configure(options: EngineOptions) = Unit
}

class EngineServicesTest {
    private fun cp(value: Int) = EngineScore.Cp(value)

    @Test
    fun reviewClassifiesByDropInWinningChances() = runTest {
        // White POV after each position: 0.2, 0.2, 0.2, -0.4, +1.0, +1.0, then mate.
        val engine = FakeEngine(
            listOf(cp(20), cp(-20), cp(20), cp(40), cp(100), cp(-100), cp(100)),
            best = listOf("e2e4", "e7e5", "g1f3"),
        )
        val game = Pgn.parseAll("1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7#").single()
        val scores = GameReviewService(engine).review(game, 10, ReviewThresholds(blunder = 15, mistake = 8, inaccuracy = 5)).toList()
        val review = (scores.last() as ReviewProgress.Completed).review
        assertEquals(cp(20), review.plies[0].eval)
        assertEquals(MoveClassification.BEST, review.plies[0].classification)
        assertEquals(MoveClassification.INACCURACY, review.plies[2].classification)
        assertEquals(MoveClassification.MISTAKE, review.plies[3].classification)
        assertEquals(EngineScore.Mate(1), review.plies.last().eval)
        assertEquals(8, scores.filterIsInstance<ReviewProgress.Running>().size)
        assertEquals(1, review.count(Side.WHITE, MoveClassification.INACCURACY))
    }

    @Test
    fun botAcceptsDrawsOnlyWhenNotBetter() = runTest {
        fun bot(score: EngineScore) = BotPlayer(FakeEngine(listOf(score, score)))
        val start = Position.START_FEN
        assertTrue(bot(cp(15)).acceptsDraw(start, emptyList(), Side.WHITE))
        assertFalse(bot(cp(16)).acceptsDraw(start, emptyList(), Side.WHITE))
        // Black to move scores +0.50 for Black: the white bot is worse and accepts.
        assertTrue(bot(cp(50)).acceptsDraw(start, listOf("e2e4"), Side.WHITE))
        assertFalse(bot(cp(50)).acceptsDraw(start, listOf("e2e4"), Side.BLACK))
        assertFalse(bot(EngineScore.Mate(3)).acceptsDraw(start, emptyList(), Side.WHITE))
        assertTrue(bot(EngineScore.Mate(-3)).acceptsDraw(start, emptyList(), Side.WHITE))
    }

    @Test
    fun botReturnsTheEngineMove() = runTest {
        val bot = BotPlayer(FakeEngine(emptyList(), best = listOf("e7e8q")))
        assertEquals("e7e8q", bot.chooseMove(Position.START_FEN, emptyList(), SearchLimit.MoveTime(1)).uci)
    }
}
