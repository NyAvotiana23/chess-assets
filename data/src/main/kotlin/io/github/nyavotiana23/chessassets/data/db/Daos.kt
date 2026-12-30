package io.github.nyavotiana23.chessassets.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** [TournamentEntity] without the snapshot, which the list does not need. */
internal data class TournamentSummaryRow(
    val id: String,
    val name: String,
    val system: PairingSystemId,
    val status: TournamentStatus,
    val currentRound: Int,
    val totalRounds: Int,
    val playerCount: Int,
    val archived: Boolean,
    val updatedAt: Long,
)

@Serializable
internal data class GameRow(@Embedded val game: GameEntity, val reviewJson: String?)

@Dao
internal interface TournamentDao {
    @Query(
        "SELECT id, name, system, status, currentRound, totalRounds, playerCount, archived, updatedAt " +
            "FROM tournament ORDER BY updatedAt DESC",
    )
    fun observeSummaries(): Flow<List<TournamentSummaryRow>>

    @Query("SELECT * FROM tournament WHERE id = :id")
    fun observe(id: String): Flow<TournamentEntity?>

    @Query("SELECT * FROM tournament WHERE id = :id")
    suspend fun get(id: String): TournamentEntity?

    @Query("SELECT id FROM tournament ORDER BY createdAt")
    suspend fun ids(): List<String>

    /** Upsert, not REPLACE: replacing the row would cascade-delete the events. */
    @Upsert
    suspend fun upsert(tournament: TournamentEntity)

    @Query("UPDATE tournament SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query("DELETE FROM tournament WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM tournament")
    suspend fun clear()

    @Insert
    suspend fun insertEvents(events: List<TournamentEventEntity>)

    @Query("SELECT payload FROM tournament_event WHERE tournamentId = :id AND seq > :afterSeq ORDER BY seq")
    suspend fun payloads(id: String, afterSeq: Long): List<String>

    @Query("SELECT MAX(seq) FROM tournament_event WHERE tournamentId = :id")
    suspend fun lastSeq(id: String): Long?
}

@Dao
internal interface GameDao {
    @Query(
        "SELECT game.*, game_review.reviewJson FROM game LEFT JOIN game_review ON game_review.gameId = game.id " +
            "ORDER BY createdAt DESC, id",
    )
    fun observeAll(): Flow<List<GameRow>>

    @Query(
        "SELECT game.*, game_review.reviewJson FROM game LEFT JOIN game_review ON game_review.gameId = game.id " +
            "ORDER BY createdAt DESC, id",
    )
    suspend fun all(): List<GameRow>

    @Query("SELECT game.*, game_review.reviewJson FROM game LEFT JOIN game_review ON game_review.gameId = game.id WHERE game.id = :id")
    suspend fun get(id: String): GameRow?

    @Upsert
    suspend fun upsert(game: GameEntity)

    @Upsert
    suspend fun upsertReview(review: GameReviewEntity)

    @Query("DELETE FROM game_review WHERE gameId = :gameId")
    suspend fun deleteReview(gameId: String)

    @Query("DELETE FROM game WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM game")
    suspend fun clear()
}

/** Time controls, repertoire and manual progress: small tables with the same few operations. */
@Dao
internal interface LibraryDao {
    @Query("SELECT * FROM time_control ORDER BY sortOrder, id")
    fun observeTimeControls(): Flow<List<TimeControlEntity>>

    @Query("SELECT * FROM time_control ORDER BY sortOrder, id")
    suspend fun timeControls(): List<TimeControlEntity>

    @Upsert
    suspend fun upsertTimeControl(control: TimeControlEntity)

    @Query("UPDATE time_control SET sortOrder = :order WHERE id = :id")
    suspend fun setOrder(id: String, order: Int)

    @Query("DELETE FROM time_control WHERE id = :id")
    suspend fun deleteTimeControl(id: String)

    @Query("DELETE FROM time_control")
    suspend fun clearTimeControls()

    @Query("SELECT * FROM repertoire ORDER BY createdAt DESC, fen")
    fun observeRepertoire(): Flow<List<RepertoireEntity>>

    @Query("SELECT * FROM repertoire ORDER BY createdAt DESC, fen")
    suspend fun repertoire(): List<RepertoireEntity>

    @Upsert
    suspend fun upsertRepertoire(entry: RepertoireEntity)

    @Query("DELETE FROM repertoire WHERE fen = :fen")
    suspend fun deleteRepertoire(fen: String)

    @Query("DELETE FROM repertoire")
    suspend fun clearRepertoire()

    @Query("SELECT * FROM manual_progress")
    fun observeProgress(): Flow<List<ManualProgressEntity>>

    @Query("SELECT * FROM manual_progress ORDER BY lessonId")
    suspend fun progress(): List<ManualProgressEntity>

    @Query("SELECT * FROM manual_progress WHERE lessonId = :lessonId")
    suspend fun progress(lessonId: String): ManualProgressEntity?

    @Upsert
    suspend fun upsertProgress(progress: ManualProgressEntity)

    @Query("DELETE FROM manual_progress")
    suspend fun clearProgress()
}
