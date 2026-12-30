package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.Side

/**
 * 64-bit Zobrist key of a position, ignoring the move clocks. Shared by the app and the opening builder.
 *
 * The scheme is our own (not chesslib's, not Polyglot's) and must never change, or `openings.db` has to be rebuilt:
 * random numbers are the SplitMix64 sequence seeded with [SEED], drawn in this order: 768 piece keys
 * (index `(side * 6 + type) * 64 + square`, side WHITE = 0, type PAWN..KING = 0..5, square a1 = 0 .. h8 = 63),
 * 1 "black to move", 4 castling rights (K, Q, k, q), 8 en passant files (a..h).
 * The en passant file counts only when a pawn of the side to move can legally capture there.
 */
object PositionKey {
    private const val SEED = 0x43686573734B6579L

    private val keys: LongArray = LongArray(781).also { out ->
        var state = SEED
        for (i in out.indices) {
            state += -0x61c8864680b583ebL
            var z = state
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            out[i] = z xor (z ushr 31)
        }
    }

    fun of(position: Position): Long {
        var key = 0L
        for (square in Square.all) {
            val piece = position.pieceAt(square) ?: continue
            key = key xor keys[(piece.side.ordinal * 6 + piece.type.ordinal) * 64 + square.index]
        }
        if (position.sideToMove == Side.BLACK) key = key xor keys[768]
        val rights = position.castling
        listOf(rights.whiteKingSide, rights.whiteQueenSide, rights.blackKingSide, rights.blackQueenSide)
            .forEachIndexed { i, held -> if (held) key = key xor keys[769 + i] }
        position.enPassant?.let { if (canCaptureEnPassant(position, it)) key = key xor keys[773 + it.file] }
        return key
    }

    private fun canCaptureEnPassant(position: Position, target: Square): Boolean {
        val pawn = Piece(position.sideToMove, PieceType.PAWN)
        return Rules.legalMoves(position).any {
            it.to == target && it.from.file != target.file && position.pieceAt(it.from) == pawn
        }
    }
}
