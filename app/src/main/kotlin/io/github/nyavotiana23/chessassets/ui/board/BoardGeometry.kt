package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.ui.geometry.Offset
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.floor
import kotlin.math.hypot

/** Square ↔ pixel mapping: [square] is the side of one square, [margin] the frame around the grid. */
data class BoardGeometry(val square: Float, val margin: Float, val orientation: Side) {
    /** The square at screen [column] and [row], both counted from the top left. */
    fun squareOf(column: Int, row: Int): Square = if (orientation == Side.WHITE) Square(column, 7 - row) else Square(7 - column, row)

    fun column(target: Square): Int = if (orientation == Side.WHITE) target.file else 7 - target.file

    fun row(target: Square): Int = if (orientation == Side.WHITE) 7 - target.rank else target.rank

    fun topLeft(target: Square): Offset = Offset(margin + column(target) * square, margin + row(target) * square)

    fun center(target: Square): Offset = topLeft(target) + Offset(square / 2, square / 2)

    /** null outside the grid. */
    fun squareAt(point: Offset): Square? {
        val column = floor((point.x - margin) / square).toInt()
        val row = floor((point.y - margin) / square).toInt()
        return if (column in 0..7 && row in 0..7) squareOf(column, row) else null
    }
}

fun isPromotion(piece: Piece, to: Square): Boolean = piece.type == PieceType.PAWN && to.rank == if (piece.side == Side.WHITE) 7 else 0

/** True when the user may pick up the piece of [from]. */
internal fun canPick(state: BoardUiState, from: Square): Boolean {
    val piece = state.position.pieceAt(from) ?: return false
    return when (state.interaction) {
        BoardInteraction.NONE -> false
        BoardInteraction.SIDE_TO_MOVE -> piece.side == state.position.sideToMove
        BoardInteraction.WHITE -> piece.side == Side.WHITE
        BoardInteraction.BLACK -> piece.side == Side.BLACK
        BoardInteraction.FREE -> true
    }
}

/**
 * True when a move from [from] to [to] may be sent: legal for the side to move, any square for a free board
 * or a premove (a piece of the side not to move).
 */
internal fun canTarget(state: BoardUiState, from: Square, to: Square): Boolean {
    if (!canPick(state, from)) return false
    if (state.interaction == BoardInteraction.FREE) return true
    val piece = state.position.pieceAt(from) ?: return false
    // A premove, unless it is another own piece (which is then selected).
    if (piece.side != state.position.sideToMove) return state.position.pieceAt(to)?.side != piece.side
    // The screen has not selected the piece yet (a very quick drag): let it decide.
    if (state.selected != from) return true
    return state.legalMoves.any { it.from == from && it.to == to }
}

/** A piece sliding from [from] to [to]. */
data class Motion(val from: Square, val to: Square, val piece: Piece)

/** How to animate from one position to the next: sliding pieces and captured ones fading out. */
data class Transition(val motions: List<Motion>, val fading: Map<Square, Piece>) {
    companion object {
        val NONE = Transition(emptyList(), emptyMap())
    }
}

/** Pairs the pieces that left a square with those that arrived. A new position altogether is not animated. */
fun transition(before: Position, after: Position): Transition {
    val changed = Square.all.filter { before.pieceAt(it) != after.pieceAt(it) }
    // A move changes 2 to 4 squares; more means another game or a jump through the move list.
    if (changed.size > 4) return Transition.NONE
    val left = changed.filter { before.pieceAt(it) != null }.toMutableList()
    val motions = mutableListOf<Motion>()
    for (to in changed) {
        val piece = after.pieceAt(to)
        val from = piece?.let { origin(before, after, left, to, it) }
        if (piece != null && from != null) {
            left.remove(from)
            motions += Motion(from, to, piece)
        }
    }
    val fading = left.filter { square -> motions.none { it.from == square } }.associateWith { requireNotNull(before.pieceAt(it)) }
    return Transition(motions, fading)
}

/** Which of the squares [left] the [piece] now on [to] came from. */
private fun origin(before: Position, after: Position, left: List<Square>, to: Square, piece: Piece): Square? =
    left.filter { it != to && before.pieceAt(it) == piece && after.pieceAt(it) != piece }
        .minByOrNull { hypot((it.file - to.file).toDouble(), (it.rank - to.rank).toDouble()) }
        // Promotion (or its takeback): the piece changes type on the way.
        ?: left.firstOrNull {
            val old = before.pieceAt(it)
            it != to && after.pieceAt(it) == null && old?.side == piece.side &&
                (old.type == PieceType.PAWN || piece.type == PieceType.PAWN)
        }
