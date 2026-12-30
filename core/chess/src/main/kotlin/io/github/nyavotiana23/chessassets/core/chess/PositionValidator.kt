@file:Suppress("UnusedParameter")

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
    fun validate(position: Position): List<ValidationError> = TODO("wave 2")
}
