package io.github.nyavotiana23.chessassets.core.chess

import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.GameResult
import kotlinx.coroutines.flow.Flow

enum class GameSource { LOCAL, BOT, IMPORT, SYNC, TOURNAMENT }

/** A game of the library. [createdAt] is epoch milliseconds; [reviewJson] is a serialized [GameReview]. */
data class SavedGame(
    val id: GameId,
    val pgn: String,
    val white: String,
    val black: String,
    /** null while unfinished. */
    val result: GameResult?,
    val source: GameSource,
    val openingName: String? = null,
    val createdAt: Long,
    val reviewJson: String? = null,
)

/** Port of the game library, implemented in `:data`. */
interface GameRepository {
    /** Newest first. */
    fun observeAll(): Flow<List<SavedGame>>

    suspend fun get(id: GameId): SavedGame?

    /** Inserts or replaces by id. */
    suspend fun save(game: SavedGame)

    suspend fun delete(id: GameId)

    /** Renames the players of a game, in the columns and in the PGN tags. */
    suspend fun rename(id: GameId, white: String, black: String)
}
