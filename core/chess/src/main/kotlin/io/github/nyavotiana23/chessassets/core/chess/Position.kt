package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.Side

/**
 * An immutable position backed by its FEN. [parse] and [of] check syntax only; use [Rules.fromFen] or
 * [PositionValidator] to know whether the position is playable.
 */
class Position private constructor(
    private val board: List<Piece?>,
    val sideToMove: Side,
    val castling: CastlingRights,
    val enPassant: Square?,
    val halfmoveClock: Int,
    val fullmoveNumber: Int,
) {
    val fen: String = buildString {
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val piece = board[rank * 8 + file]
                if (piece == null) {
                    empty++
                } else {
                    if (empty > 0) append(empty)
                    empty = 0
                    append(piece.fenChar)
                }
            }
            if (empty > 0) append(empty)
            if (rank > 0) append('/')
        }
        append(if (sideToMove == Side.WHITE) " w " else " b ")
        append(castling.toFen())
        append(' ').append(enPassant?.name ?: "-")
        append(' ').append(halfmoveClock)
        append(' ').append(fullmoveNumber)
    }

    fun pieceAt(square: Square): Piece? = board[square.index]

    fun pieces(): Map<Square, Piece> = Square.all.mapNotNull { s -> pieceAt(s)?.let { s to it } }.toMap()

    override fun equals(other: Any?): Boolean = other is Position && other.fen == fen

    override fun hashCode(): Int = fen.hashCode()

    override fun toString(): String = fen

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        val START: Position = requireNotNull(parse(START_FEN))

        fun of(
            pieces: Map<Square, Piece>,
            sideToMove: Side = Side.WHITE,
            castling: CastlingRights = CastlingRights(),
            enPassant: Square? = null,
            halfmoveClock: Int = 0,
            fullmoveNumber: Int = 1,
        ): Position = Position(Square.all.map { pieces[it] }, sideToMove, castling, enPassant, halfmoveClock, fullmoveNumber)

        /** Parses a FEN; the move counters may be omitted. Returns null when the text is not a FEN. */
        fun parse(fen: String): Position? {
            val fields = fen.trim().split(Regex("\\s+"))
            if (fields.size !in 4..6) return null
            val pieces = parsePlacement(fields[0]) ?: return null
            val side = when (fields[1]) {
                "w" -> Side.WHITE
                "b" -> Side.BLACK
                else -> return null
            }
            if (!fields[2].matches(Regex("-|K?Q?k?q?"))) return null
            val rights = CastlingRights('K' in fields[2], 'Q' in fields[2], 'k' in fields[2], 'q' in fields[2])
            val enPassant = if (fields[3] == "-") null else Square.parse(fields[3]) ?: return null
            val half = fields.getOrNull(4)?.let { counter(it) ?: return null } ?: 0
            val full = fields.getOrNull(5)?.let { counter(it) ?: return null } ?: 1
            return of(pieces, side, rights, enPassant, half, full)
        }

        /** The draw rules compute with these numbers, so the limit is far beyond any real game but safe. */
        private fun counter(text: String): Int? = text.toIntOrNull()?.takeIf { it in 0..9999 }

        private fun parsePlacement(text: String): Map<Square, Piece>? {
            val ranks = text.split('/')
            if (ranks.size != 8) return null
            val pieces = mutableMapOf<Square, Piece>()
            ranks.forEachIndexed { row, rankText ->
                var file = 0
                for (char in rankText) {
                    if (char in '1'..'8') {
                        file += char - '0'
                    } else {
                        val piece = Piece.fromFenChar(char) ?: return null
                        if (file > 7) return null
                        pieces[Square(file++, 7 - row)] = piece
                    }
                }
                if (file != 8) return null
            }
            return pieces
        }
    }
}
