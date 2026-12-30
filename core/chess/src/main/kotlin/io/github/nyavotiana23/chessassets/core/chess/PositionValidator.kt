package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.Side

/** Why a position cannot be played (PRD F9.2). */
sealed interface ValidationError {
    data class MissingKing(val side: Side) : ValidationError

    data class TooManyKings(val side: Side, val count: Int) : ValidationError

    data class PawnOnBackRank(val square: Square) : ValidationError

    /** The side not to move is in check. */
    data class OpponentInCheck(val side: Side) : ValidationError

    data class InvalidCastlingRight(val side: Side, val kingSide: Boolean) : ValidationError

    data class InvalidEnPassant(val square: Square) : ValidationError

    /** More than 16 pieces or 8 pawns for one side; the engine does not accept such positions. */
    data class TooManyPieces(val side: Side) : ValidationError
}

object PositionValidator {
    /** Empty when the position is playable. */
    fun validate(position: Position): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        val pieces = position.pieces()
        var kingsOk = true
        for (side in Side.entries) {
            val own = pieces.values.filter { it.side == side }
            val kings = own.count { it.type == PieceType.KING }
            if (kings == 0) errors += ValidationError.MissingKing(side)
            if (kings > 1) errors += ValidationError.TooManyKings(side, kings)
            if (kings != 1) kingsOk = false
            if (own.size > 16 || own.count { it.type == PieceType.PAWN } > 8) errors += ValidationError.TooManyPieces(side)
        }
        pieces.filter { (square, piece) -> piece.type == PieceType.PAWN && (square.rank == 0 || square.rank == 7) }
            .forEach { errors += ValidationError.PawnOnBackRank(it.key) }
        errors += castlingErrors(position)
        position.enPassant?.let { if (!enPassantOk(position, it)) errors += ValidationError.InvalidEnPassant(it) }
        if (kingsOk) {
            val waiting = position.sideToMove.opposite
            val king = pieces.entries.first { it.value == Piece(waiting, PieceType.KING) }.key
            if (Rules.isAttacked(position, king, position.sideToMove)) errors += ValidationError.OpponentInCheck(waiting)
        }
        return errors
    }

    private fun castlingErrors(position: Position): List<ValidationError> {
        val rights = position.castling
        val held = listOf(
            Triple(Side.WHITE, true, rights.whiteKingSide),
            Triple(Side.WHITE, false, rights.whiteQueenSide),
            Triple(Side.BLACK, true, rights.blackKingSide),
            Triple(Side.BLACK, false, rights.blackQueenSide),
        )
        return held.filter { it.third }.mapNotNull { (side, kingSide, _) ->
            val rank = if (side == Side.WHITE) 0 else 7
            val consistent = position.pieceAt(Square(4, rank)) == Piece(side, PieceType.KING) &&
                position.pieceAt(Square(if (kingSide) 7 else 0, rank)) == Piece(side, PieceType.ROOK)
            if (consistent) null else ValidationError.InvalidCastlingRight(side, kingSide)
        }
    }

    /** The square behind a pawn of the side that just moved, after a double step. */
    private fun enPassantOk(position: Position, square: Square): Boolean {
        val white = position.sideToMove == Side.WHITE
        if (square.rank != if (white) 5 else 2) return false
        val step = if (white) -1 else 1
        return position.pieceAt(square) == null &&
            position.pieceAt(Square(square.file, square.rank - step)) == null &&
            position.pieceAt(Square(square.file, square.rank + step)) == Piece(position.sideToMove.opposite, PieceType.PAWN)
    }
}
