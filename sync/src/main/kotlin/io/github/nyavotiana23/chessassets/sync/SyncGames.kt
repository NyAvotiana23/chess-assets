package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.Pgn
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.model.GameId
import java.util.UUID

private const val MAX_PGN_CHARS = 4_000_000

/** Saves the games of a received PGN text (PRD F3.8); returns how many. */
internal suspend fun GameRepository.importReceived(text: String, now: Long): Int {
    if (text.length > MAX_PGN_CHARS) return 0
    val games = Pgn.parseAll(text).filter { it.tags.isNotEmpty() || it.tree != GameTree.start() }
    for (game in games) {
        save(
            SavedGame(
                id = GameId(UUID.randomUUID().toString()),
                pgn = Pgn.write(game, includeEvals = true),
                white = game.tags["White"] ?: "?",
                black = game.tags["Black"] ?: "?",
                result = game.result,
                source = GameSource.SYNC,
                openingName = game.tags["Opening"],
                createdAt = now,
            ),
        )
    }
    return games.size
}
