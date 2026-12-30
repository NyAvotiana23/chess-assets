package io.github.nyavotiana23.chessassets.data

import androidx.room.withTransaction
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import io.github.nyavotiana23.chessassets.data.db.ChessAssetsDatabase
import io.github.nyavotiana23.chessassets.data.db.TournamentEntity
import io.github.nyavotiana23.chessassets.data.db.TournamentEventEntity
import io.github.nyavotiana23.chessassets.data.db.storageJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

internal const val SNAPSHOT_INTERVAL = 20

/** Event log in Room. [reducer] is the domain `reduce`; it is a parameter so the plumbing can be tested alone. */
internal class RoomTournamentRepository(
    private val db: ChessAssetsDatabase,
    private val dispatchers: DispatcherProvider,
    private val reducer: (TournamentState, TournamentEvent) -> TournamentState,
) : TournamentRepository {
    private val dao = db.tournaments()

    override fun observeAll(): Flow<List<TournamentSummary>> = dao.observeSummaries().map { rows ->
        rows.map {
            TournamentSummary(
                id = TournamentId(it.id),
                name = it.name,
                system = it.system,
                status = it.status,
                currentRound = it.currentRound,
                totalRounds = it.totalRounds,
                playerCount = it.playerCount,
                archived = it.archived,
                updatedAt = it.updatedAt,
            )
        }
    }

    // Every append rewrites the tournament row, which re-emits here.
    override fun observe(id: TournamentId): Flow<TournamentState?> =
        dao.observe(id.value).map { row -> row?.let { load(it) } }.flowOn(dispatchers.default)

    override suspend fun append(id: TournamentId, events: List<TournamentEvent>) {
        if (events.isEmpty()) return
        db.withTransaction {
            val row = dao.get(id.value)
            val lastSeq = dao.lastSeq(id.value) ?: 0
            events.forEachIndexed { index, event ->
                check(event.seq == lastSeq + index + 1) { "event seq ${event.seq}, expected ${lastSeq + index + 1}" }
            }
            val state = events.fold(row?.let { load(it) } ?: TournamentState(id), reducer)
            val newSeq = events.last().seq
            val takeSnapshot = newSeq - (row?.snapshotSeq ?: 0) >= SNAPSHOT_INTERVAL
            // The tournament row goes first: the events reference it.
            dao.upsert(
                summarize(state).copy(
                    archived = row?.archived ?: false,
                    createdAt = row?.createdAt ?: events.first().at,
                    updatedAt = events.last().at,
                    snapshot = if (takeSnapshot) encodeSnapshot(state) else row?.snapshot,
                    snapshotSeq = if (takeSnapshot) newSeq else row?.snapshotSeq ?: 0,
                ),
            )
            dao.insertEvents(events.map { toEntity(id, it) })
        }
    }

    override suspend fun events(id: TournamentId, afterSeq: Long): List<TournamentEvent> =
        dao.payloads(id.value, afterSeq).map { storageJson.decodeFromString(TournamentEvent.serializer(), it) }

    override suspend fun delete(id: TournamentId) = dao.delete(id.value)

    override suspend fun setArchived(id: TournamentId, archived: Boolean) = dao.setArchived(id.value, archived)

    /** Snapshot plus later events. An unreadable snapshot (older format) falls back to a full replay. */
    private suspend fun load(row: TournamentEntity): TournamentState {
        val id = TournamentId(row.id)
        val events = events(id)
        val snapshot = row.snapshot?.let {
            runCatching { storageJson.decodeFromString(TournamentState.serializer(), it) }.getOrNull()
        }
        if (snapshot == null) return events.fold(TournamentState(id), reducer)
        val (included, later) = events.partition { it.seq <= row.snapshotSeq }
        return later.fold(snapshot.copy(auditLog = included), reducer)
    }

    /** The audit log is the event table; keeping it out of the snapshot keeps the row small. */
    private fun encodeSnapshot(state: TournamentState): String =
        storageJson.encodeToString(TournamentState.serializer(), state.copy(auditLog = emptyList()))

    private fun toEntity(id: TournamentId, event: TournamentEvent): TournamentEventEntity {
        val json = storageJson.encodeToJsonElement(TournamentEvent.serializer(), event)
        val type = (json.jsonObject["type"] as JsonPrimitive).content
        return TournamentEventEntity(id.value, event.seq, type, json.toString(), event.at)
    }
}

/** The list screen's columns; the dates, archive flag and snapshot are filled in by the caller. */
private fun summarize(state: TournamentState): TournamentEntity {
    val knockout = state.config.system == PairingSystemId.KNOCKOUT
    val current = if (knockout) {
        state.knockoutMatches.filter { it.winner == null }.minOfOrNull { it.round }
            ?: state.knockoutMatches.maxOfOrNull { it.round }
    } else {
        state.rounds.firstOrNull { !it.isComplete }?.number ?: state.rounds.lastOrNull()?.number
    }
    val total = when (state.config.system) {
        PairingSystemId.KNOCKOUT -> state.knockoutMatches.maxOfOrNull { it.round }
        PairingSystemId.ROUND_ROBIN, PairingSystemId.DOUBLE_ROUND_ROBIN -> state.rounds.size.takeIf { it > 0 }
        PairingSystemId.SWISS_DUTCH, PairingSystemId.SWISS_BAKU -> null
    } ?: state.config.rounds
    return TournamentEntity(
        id = state.id.value,
        name = state.config.name,
        system = state.config.system,
        status = state.status,
        currentRound = current ?: 0,
        totalRounds = total,
        playerCount = state.players.size,
        archived = false,
        createdAt = 0,
        updatedAt = 0,
        snapshot = null,
        snapshotSeq = 0,
    )
}
