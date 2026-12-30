@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import kotlinx.serialization.Serializable

@Serializable
enum class TournamentStatus { DRAFT, RUNNING, FINISHED }

/** The fold of a tournament's events; also stored as a snapshot. */
@Serializable
data class TournamentState(
    val id: TournamentId,
    val config: TournamentConfig = TournamentConfig(),
    val players: Map<PlayerId, Player> = emptyMap(),
    /** Starting rank, best first. */
    val seeding: List<PlayerId> = emptyList(),
    /** For round robin all rounds are present from the start. */
    val rounds: List<Round> = emptyList(),
    /** Player to the first round they are no longer paired in. */
    val withdrawals: Map<PlayerId, Int> = emptyMap(),
    /** Round number to the players asking for a bye. */
    val requestedByes: Map<Int, Set<PlayerId>> = emptyMap(),
    /** Player to the points granted per missed round. */
    val lateEntries: Map<PlayerId, Score> = emptyMap(),
    val status: TournamentStatus = TournamentStatus.DRAFT,
    /** Colour of the top seed in round 1. */
    val initialColor: Side = Side.WHITE,
    val knockoutMatches: List<KnockoutMatch> = emptyList(),
    /** Every applied event, oldest first (PRD F2.24). */
    val auditLog: List<TournamentEvent> = emptyList(),
) {
    val lastSeq: Long get() = auditLog.lastOrNull()?.seq ?: 0
}

/** Pure: applies one event. */
fun reduce(state: TournamentState, event: TournamentEvent): TournamentState = TODO("wave 2")

fun replay(id: TournamentId, events: List<TournamentEvent>): TournamentState = events.fold(TournamentState(id), ::reduce)
