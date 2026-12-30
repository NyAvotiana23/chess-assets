package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.TournamentId
import kotlinx.coroutines.flow.Flow

data class TournamentSummary(
    val id: TournamentId,
    val name: String,
    val system: PairingSystemId,
    val status: TournamentStatus,
    val currentRound: Int,
    val totalRounds: Int,
    val playerCount: Int,
    val archived: Boolean,
    /** Epoch milliseconds. */
    val updatedAt: Long,
)

/** Port of tournament persistence, implemented in `:data`. */
interface TournamentRepository {
    fun observeAll(): Flow<List<TournamentSummary>>

    /** null when the tournament does not exist. */
    fun observe(id: TournamentId): Flow<TournamentState?>

    /**
     * Appends events in one transaction, creating the tournament with the first event. An event whose seq
     * is not the last seq plus one is rejected with [IllegalStateException] and nothing is written.
     */
    suspend fun append(id: TournamentId, events: List<TournamentEvent>)

    /** Events with a seq greater than [afterSeq], oldest first. */
    suspend fun events(id: TournamentId, afterSeq: Long = 0): List<TournamentEvent>

    suspend fun delete(id: TournamentId)

    suspend fun setArchived(id: TournamentId, archived: Boolean)
}
