@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score

@JvmInline
value class TiebreakValue(val value: Double) : Comparable<TiebreakValue> {
    override fun compareTo(other: TiebreakValue): Int = value.compareTo(other.value)
}

/**
 * Input of a tiebreak: the state up to round [throughRound]; [tied] is the group of players still equal,
 * used by direct encounter.
 */
data class TiebreakContext(
    val state: TournamentState,
    val throughRound: Int = state.rounds.size,
    val tied: Set<PlayerId> = state.players.keys,
)

/** One implementation per FIDE C.07 code. */
interface Tiebreak {
    /** "BH", "BH-C1", "SB", "DE", ... as in [TiebreakCode.code]. */
    val code: String

    fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue>
}

data class Standing(
    val rank: Int,
    /** "3", or "3–4" for players still tied after all tiebreaks. */
    val rankLabel: String,
    val player: Player,
    val points: Score,
    /** In the order of the configured tiebreaks. */
    val tiebreaks: List<TiebreakValue>,
    val gamesPlayed: Int,
)

class StandingsCalculator {
    fun standings(state: TournamentState, throughRound: Int = state.rounds.size): List<Standing> = TODO("wave 2")
}
