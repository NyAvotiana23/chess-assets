@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.GameResult

/**
 * A parsed game. A non-standard start position is carried by the root of [tree] (PGN SetUp/FEN tags).
 * [result] is null for an unfinished game ("*"). [warnings] lists what could not be read.
 */
data class PgnGame(
    val tags: Map<String, String> = emptyMap(),
    val tree: GameTree = GameTree.start(),
    val result: GameResult? = null,
    val warnings: List<String> = emptyList(),
)

object Pgn {
    /** Parses every game of [text], with variations, comments, NAGs and `[%eval]`. Never throws on bad input. */
    fun parseAll(text: String): List<PgnGame> = TODO("wave 2")

    /** Writes one game; [includeEvals] adds `{[%eval 0.35]}` comments. */
    fun write(game: PgnGame, includeEvals: Boolean = false): String = TODO("wave 2")
}
