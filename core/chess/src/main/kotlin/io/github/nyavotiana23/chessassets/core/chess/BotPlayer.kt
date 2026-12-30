@file:Suppress("UnusedParameter", "UnusedPrivateProperty")

package io.github.nyavotiana23.chessassets.core.chess

/** The full-strength opponent of PRD F8. */
class BotPlayer(private val engine: ChessEngine) {
    /**
     * The bot's move after [moves] (UCI) from [startFen]. [limit] is [SearchLimit.MoveTime] without a clock,
     * [SearchLimit.Clock] with one.
     * @throws EngineError
     */
    suspend fun chooseMove(startFen: String, moves: List<String>, limit: SearchLimit): Move = TODO("wave 2")

    /** True when the bot's own evaluation is at most +0.15 (PRD F8.7). */
    suspend fun acceptsDraw(startFen: String, moves: List<String>): Boolean = TODO("wave 2")
}
