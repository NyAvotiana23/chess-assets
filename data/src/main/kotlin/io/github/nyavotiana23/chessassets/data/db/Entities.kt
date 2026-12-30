package io.github.nyavotiana23.chessassets.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** JSON used for everything stored or exported; tolerant of fields added or removed by other versions. */
internal val storageJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

/** The summary columns are derived from the events; [snapshot] is the state at [snapshotSeq] without its audit log. */
@Entity(tableName = "tournament")
internal data class TournamentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val system: PairingSystemId,
    val status: TournamentStatus,
    val currentRound: Int,
    val totalRounds: Int,
    val playerCount: Int,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val snapshot: String?,
    val snapshotSeq: Long,
)

@Entity(
    tableName = "tournament_event",
    primaryKeys = ["tournamentId", "seq"],
    foreignKeys = [
        ForeignKey(
            entity = TournamentEntity::class,
            parentColumns = ["id"],
            childColumns = ["tournamentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class TournamentEventEntity(val tournamentId: String, val seq: Long, val type: String, val payload: String, val at: Long)

@Serializable
@Entity(tableName = "game")
internal data class GameEntity(
    @PrimaryKey val id: String,
    val pgn: String,
    val white: String,
    val black: String,
    val result: GameResult?,
    val source: GameSource,
    val openingName: String?,
    val createdAt: Long,
)

@Entity(
    tableName = "game_review",
    foreignKeys = [
        ForeignKey(entity = GameEntity::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE),
    ],
)
internal data class GameReviewEntity(@PrimaryKey val gameId: String, val reviewJson: String)

@Serializable
@Entity(tableName = "time_control")
internal data class TimeControlEntity(@PrimaryKey val id: String, val controlJson: String, val sortOrder: Int)

@Serializable
@Entity(tableName = "repertoire")
internal data class RepertoireEntity(@PrimaryKey val fen: String, val label: String, val createdAt: Long)

@Serializable
@Entity(tableName = "manual_progress")
internal data class ManualProgressEntity(@PrimaryKey val lessonId: String, val read: Boolean, val solved: Set<String>)

internal class Converters {
    @TypeConverter
    fun fromSet(value: Set<String>): String = storageJson.encodeToString(value)

    @TypeConverter
    fun toSet(value: String): Set<String> = storageJson.decodeFromString(value)
}
