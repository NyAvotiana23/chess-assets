@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.core.chess

/** 64-bit Zobrist key of a position, ignoring the move clocks. Shared by the app and the opening builder. */
object PositionKey {
    fun of(position: Position): Long = TODO("wave 2")
}
