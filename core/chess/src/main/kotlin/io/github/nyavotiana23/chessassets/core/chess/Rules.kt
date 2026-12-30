@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.Side

enum class DrawReason { STALEMATE, INSUFFICIENT_MATERIAL, THREEFOLD, FIVEFOLD, FIFTY_MOVES, SEVENTY_FIVE_MOVES, AGREEMENT }

enum class WinReason { CHECKMATE, RESIGNATION, TIMEOUT, FORFEIT }

sealed interface GameOutcome {
    data class Win(val winner: Side, val reason: WinReason) : GameOutcome

    data class Draw(val reason: DrawReason) : GameOutcome
}

sealed interface FenResult {
    data class Ok(val position: Position) : FenResult

    /** The text is not a FEN. */
    data object Malformed : FenResult

    /** A FEN, but not a legal position. */
    data class Illegal(val errors: List<ValidationError>) : FenResult
}

/** Chess rules over our own types. chesslib stays an implementation detail behind this object. */
object Rules {
    fun legalMoves(position: Position): List<Move> = TODO("wave 2")

    /** @throws IllegalArgumentException when [move] is not legal in [position]. */
    fun play(position: Position, move: Move): Position = TODO("wave 2")

    fun isCheck(position: Position): Boolean = TODO("wave 2")

    fun isCheckmate(position: Position): Boolean = TODO("wave 2")

    fun isStalemate(position: Position): Boolean = TODO("wave 2")

    fun isInsufficientMaterial(position: Position): Boolean = TODO("wave 2")

    /** SAN of a legal [move], with check and mate suffixes. */
    fun san(position: Position, move: Move): String = TODO("wave 2")

    /** Returns null when [san] is not a legal move in [position]. */
    fun parseSan(position: Position, san: String): Move? = TODO("wave 2")

    fun fromFen(fen: String): FenResult = TODO("wave 2")

    /**
     * How the game stands after the positions [history] (oldest first, current last): an automatic end
     * (mate, stalemate, insufficient material, fivefold, 75 moves) or null when the game goes on.
     */
    fun outcome(history: List<Position>): GameOutcome? = TODO("wave 2")

    /** A draw the player to move may claim now (threefold or fifty moves), or null. PRD F7.5. */
    fun claimableDraw(history: List<Position>): DrawReason? = TODO("wave 2")
}
