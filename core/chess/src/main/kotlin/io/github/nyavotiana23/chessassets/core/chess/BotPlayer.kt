package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.Side
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.lastOrNull

/** Highest evaluation, from the bot's side, at which it still accepts a draw (+0.15, PRD F8.7). */
private const val DRAW_ACCEPT_CP = 15

/** The full-strength opponent of PRD F8. */
class BotPlayer(private val engine: ChessEngine) {
    /**
     * The bot's move after [moves] (UCI) from [startFen]. [limit] is [SearchLimit.MoveTime] without a clock,
     * [SearchLimit.Clock] with one.
     * @throws EngineError
     */
    suspend fun chooseMove(startFen: String, moves: List<String>, limit: SearchLimit): Move {
        val uci = engine.bestMove(SearchRequest(startFen, moves, limit)).uci
        return Move.parse(uci) ?: throw EngineError.Crashed("unreadable engine move: $uci")
    }

    /**
     * True when the bot, playing [botSide], evaluates the position at +0.15 or less (PRD F8.7).
     * @throws EngineError
     */
    suspend fun acceptsDraw(startFen: String, moves: List<String>, botSide: Side, timeMs: Long = 1_000): Boolean {
        val request = AnalysisRequest(startFen, moves, limit = SearchLimit.MoveTime(timeMs))
        val score = engine.analyse(request).filter { it.lines.isNotEmpty() }.lastOrNull()?.lines?.first()?.score
            ?: throw EngineError.Crashed("the engine returned no evaluation")
        // The engine scores for the side to move.
        val start = Position.parse(startFen) ?: throw EngineError.IllegalPosition(startFen)
        val sideToMove = if (moves.size % 2 == 0) start.sideToMove else start.sideToMove.opposite
        val sign = if (sideToMove == botSide) 1 else -1
        return when (score) {
            is EngineScore.Cp -> score.value * sign <= DRAW_ACCEPT_CP
            is EngineScore.Mate -> score.moves * sign < 0
        }
    }
}
