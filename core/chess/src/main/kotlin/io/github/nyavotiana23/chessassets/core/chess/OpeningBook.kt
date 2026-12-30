package io.github.nyavotiana23.chessassets.core.chess

import kotlinx.coroutines.flow.Flow

/** A named position of lichess-org/chess-openings. [pgn] is the move text leading to it. */
data class Opening(val eco: String, val name: String, val pgn: String, val key: Long)

data class BookMove(val uci: String, val white: Long, val draws: Long, val black: Long, val averageRating: Int) {
    val games: Long get() = white + draws + black
}

/** [eval] is from White's point of view. */
data class BookPosition(val eco: String?, val name: String?, val eval: EngineScore?, val depth: Int?)

/** Read access to the bundled openings database (ARCHITECTURE §6.5), implemented in `:data`. */
interface OpeningBook {
    /** Continuations of the position, most played first. Empty = out of book. */
    suspend fun moves(key: Long): List<BookMove>

    suspend fun position(key: Long): BookPosition?

    /** By name or ECO code. */
    suspend fun search(text: String): List<Opening>

    /** All openings of an ECO family, 'A' to 'E'. */
    suspend fun family(ecoLetter: Char): List<Opening>
}

/** "My repertoire" (PRD F5.8, F9.3). */
data class RepertoireEntry(val fen: String, val label: String, val createdAt: Long)

/** Implemented in `:data`. */
interface RepertoireRepository {
    fun observeAll(): Flow<List<RepertoireEntry>>

    /** Inserts or replaces by FEN. */
    suspend fun save(entry: RepertoireEntry)

    suspend fun delete(fen: String)
}
