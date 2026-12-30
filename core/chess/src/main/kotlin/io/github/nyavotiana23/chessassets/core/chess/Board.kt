package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.Side

/** file 0..7 = a..h, rank 0..7 = 1..8. */
data class Square(val file: Int, val rank: Int) {
    init {
        require(file in 0..7 && rank in 0..7) { "square off the board: $file, $rank" }
    }

    /** "e4" */
    val name: String get() = "${'a' + file}${rank + 1}"

    /** 0 = a1, 7 = h1, 63 = h8. */
    val index: Int get() = rank * 8 + file

    override fun toString(): String = name

    companion object {
        fun parse(text: String): Square? =
            if (text.length == 2 && text[0] in 'a'..'h' && text[1] in '1'..'8') Square(text[0] - 'a', text[1] - '1') else null

        fun ofIndex(index: Int): Square = Square(index % 8, index / 8)

        val all: List<Square> = (0..63).map(::ofIndex)
    }
}

enum class PieceType(val letter: Char) {
    PAWN('p'),
    KNIGHT('n'),
    BISHOP('b'),
    ROOK('r'),
    QUEEN('q'),
    KING('k'),
    ;

    companion object {
        fun fromLetter(letter: Char): PieceType? = entries.firstOrNull { it.letter == letter.lowercaseChar() }
    }
}

data class Piece(val side: Side, val type: PieceType) {
    val fenChar: Char get() = if (side == Side.WHITE) type.letter.uppercaseChar() else type.letter

    companion object {
        fun fromFenChar(char: Char): Piece? =
            PieceType.fromLetter(char)?.let { Piece(if (char.isUpperCase()) Side.WHITE else Side.BLACK, it) }
    }
}

data class Move(val from: Square, val to: Square, val promotion: PieceType? = null) {
    val uci: String get() = from.name + to.name + (promotion?.letter?.toString() ?: "")

    companion object {
        /** "e2e4", "e7e8q". */
        fun parse(uci: String): Move? {
            if (uci.length !in 4..5) return null
            val from = Square.parse(uci.substring(0, 2)) ?: return null
            val to = Square.parse(uci.substring(2, 4)) ?: return null
            val promotion = if (uci.length == 5) PieceType.fromLetter(uci[4]) ?: return null else null
            return Move(from, to, promotion)
        }
    }
}

data class CastlingRights(
    val whiteKingSide: Boolean = false,
    val whiteQueenSide: Boolean = false,
    val blackKingSide: Boolean = false,
    val blackQueenSide: Boolean = false,
) {
    fun toFen(): String = buildString {
        if (whiteKingSide) append('K')
        if (whiteQueenSide) append('Q')
        if (blackKingSide) append('k')
        if (blackQueenSide) append('q')
    }.ifEmpty { "-" }
}
