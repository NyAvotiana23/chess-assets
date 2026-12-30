package io.github.nyavotiana23.chessassets.ui.board

import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.model.Side

private val START_COUNT = mapOf(
    PieceType.QUEEN to 1,
    PieceType.ROOK to 2,
    PieceType.BISHOP to 2,
    PieceType.KNIGHT to 2,
    PieceType.PAWN to 8,
)

private val VALUE = mapOf(
    PieceType.QUEEN to 9,
    PieceType.ROOK to 5,
    PieceType.BISHOP to 3,
    PieceType.KNIGHT to 3,
    PieceType.PAWN to 1,
)

/** Captured pieces and the material lead, for the player bars. */
data class MaterialBalance(private val whiteCaptured: List<PieceType>, private val blackCaptured: List<PieceType>, private val lead: Int) {
    /** The pieces [side] has taken (they belong to the opponent), most valuable first. */
    fun captured(side: Side): List<PieceType> = if (side == Side.WHITE) whiteCaptured else blackCaptured

    /** +N for the side ahead in material, 0 otherwise. */
    fun advantage(side: Side): Int = maxOf(0, if (side == Side.WHITE) lead else -lead)

    companion object {
        fun of(position: Position): MaterialBalance {
            val pieces = position.pieces().values

            // ponytail: promoted pieces can hide a capture of the same type; exact lists need the move history.
            fun missing(side: Side): List<PieceType> = START_COUNT.flatMap { (type, start) ->
                List(maxOf(0, start - pieces.count { it.side == side && it.type == type })) { type }
            }
            val lead = pieces.sumOf { (VALUE[it.type] ?: 0) * if (it.side == Side.WHITE) 1 else -1 }
            return MaterialBalance(missing(Side.BLACK), missing(Side.WHITE), lead)
        }
    }
}
