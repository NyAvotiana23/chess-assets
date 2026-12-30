package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Side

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

/** Prize categories (PRD F2.27). */
sealed interface PlayerCategory {
    data object Women : PlayerCategory

    /** U8, U10 ... U20: at most [age] years old during the year of the tournament. */
    data class Junior(val age: Int) : PlayerCategory

    /** Both bounds inclusive; unrated players are not in any bracket. */
    data class RatingBracket(val min: Int = 0, val max: Int = Int.MAX_VALUE) : PlayerCategory

    data object Unrated : PlayerCategory

    data class Club(val name: String) : PlayerCategory

    fun contains(player: Player, year: Int): Boolean = when (this) {
        Women -> player.gender == Gender.FEMALE
        is Junior -> player.birthYear?.let { year - it <= age } == true
        is RatingBracket -> player.rating?.let { it in min..max } == true
        Unrated -> player.rating == null
        is Club -> player.club?.trim().equals(name.trim(), ignoreCase = true)
    }
}

/** One game or unplayed round on a player card (PRD F2.28). */
data class CardLine(
    val round: Int,
    val kind: EntryKind,
    val opponent: Player?,
    val color: Side?,
    val points: Score,
    val runningScore: Score,
)

data class PlayerCard(val player: Player, val startingRank: Int, val lines: List<CardLine>, val performanceRating: Int?)

/** Rows in standings order; cells[i][j] lists what row i scored against row j, one per meeting. */
data class CrossTable(val rows: List<Standing>, val cells: List<List<List<RoundEntry>>>)

/** Rows in standings order; each row has one entry per round (PRD F2.29). */
data class ProgressRow(val standing: Standing, val rounds: List<CardLine>)

class StandingsCalculator {
    fun standings(state: TournamentState, throughRound: Int = state.rounds.size): List<Standing> {
        val history = state.history(throughRound)
        val knockout = state.config.system == PairingSystemId.KNOCKOUT
        val points = history.mapValues { (_, entries) -> Score(entries.sumOf { it.points.halfPoints }) }
        val first: (PlayerId) -> Double = if (knockout) knockoutProgress(state) else { id -> points.getValue(id).toPoints() }

        var groups = split(state.seeding, first)
        val values = state.seeding.associateWith { mutableListOf<TiebreakValue>() }
        for (code in if (knockout) emptyList() else state.config.tiebreaks) {
            val tiebreak = tiebreakFor(code)
            val context = TiebreakContext(state, throughRound)
            if (code == TiebreakCode.DIRECT_ENCOUNTER) {
                groups = groups.flatMap { group ->
                    val computed = tiebreak.compute(context.copy(tied = group.toSet()))
                    group.forEach { values.getValue(it) += computed.getValue(it) }
                    directEncounter(tiebreak, context, group, computed)
                }
            } else {
                val computed = tiebreak.compute(context)
                state.seeding.forEach { values.getValue(it) += computed.getValue(it) }
                groups = groups.flatMap { group -> split(group) { computed.getValue(it).value } }
            }
        }
        return ranked(
            groups.map { group ->
                group.map { id ->
                    val games = history.getValue(id).count { it.kind == EntryKind.GAME }
                    Standing(0, "", state.players.getValue(id), points.getValue(id), values.getValue(id), games)
                }
            },
        )
    }

    /** The players of [category] only, ranked among themselves. */
    fun category(state: TournamentState, category: PlayerCategory, throughRound: Int = state.rounds.size): List<Standing> {
        val year = tournamentYear(state)
        val groups = standings(state, throughRound).groupBy { it.rank }.values
        return ranked(groups.map { group -> group.filter { category.contains(it.player, year) } })
    }

    fun playerCard(state: TournamentState, id: PlayerId, throughRound: Int = state.rounds.size): PlayerCard {
        val entries = state.history(throughRound).getValue(id)
        return PlayerCard(
            state.players.getValue(id),
            state.seeding.indexOf(id) + 1,
            cardLines(state, entries),
            performanceRating(state, entries),
        )
    }

    fun crossTable(state: TournamentState, throughRound: Int = state.rounds.size): CrossTable {
        val rows = standings(state, throughRound)
        val history = state.history(throughRound)
        val cells = rows.map { row ->
            val met = history.getValue(row.player.id).groupBy { it.opponent }
            rows.map { met[it.player.id].orEmpty() }
        }
        return CrossTable(rows, cells)
    }

    fun progressTable(state: TournamentState, throughRound: Int = state.rounds.size): List<ProgressRow> {
        val history = state.history(throughRound)
        return standings(state, throughRound).map { ProgressRow(it, cardLines(state, history.getValue(it.player.id))) }
    }

    private fun cardLines(state: TournamentState, entries: List<RoundEntry>): List<CardLine> {
        var total = Score.ZERO
        return entries.map {
            total += it.points
            CardLine(it.round, it.kind, state.players[it.opponent], it.color, it.points, total)
        }
    }

    private fun directEncounter(
        tiebreak: Tiebreak,
        context: TiebreakContext,
        group: List<PlayerId>,
        computed: Map<PlayerId, TiebreakValue>,
    ): List<List<PlayerId>> {
        val parts = split(group) { computed.getValue(it).value }
        if (parts.size == 1) return parts
        // Art. 6.2: apply again inside each subgroup that is still tied.
        return parts.flatMap { part ->
            if (part.size ==
                1
            ) {
                listOf(part)
            } else {
                directEncounter(tiebreak, context, part, tiebreak.compute(context.copy(tied = part.toSet())))
            }
        }
    }

    /** Best group first; the order of [ids] is kept inside a group. */
    private fun split(ids: List<PlayerId>, value: (PlayerId) -> Double): List<List<PlayerId>> =
        ids.groupBy(value).entries.sortedByDescending { it.key }.map { it.value }

    private fun ranked(groups: Collection<List<Standing>>): List<Standing> {
        var position = 1
        return groups.flatMap { group ->
            val last = position + group.size - 1
            val label = if (group.size == 1) "$position" else "$position–$last"
            val rank = position
            position += group.size
            group.map { it.copy(rank = rank, rankLabel = label) }
        }
    }

    /** How far each player went: the round they are out in, plus one for the champion. */
    private fun knockoutProgress(state: TournamentState): (PlayerId) -> Double {
        val progress = mutableMapOf<PlayerId, Double>()
        val matches = state.knockoutMatches
        val finalRound = matches.maxOfOrNull { it.round } ?: 0
        for (match in matches.filter { !it.thirdPlace }.sortedBy { it.round }) {
            listOfNotNull(match.playerA, match.playerB).forEach { progress[it] = match.round + if (match.winner == null) HALF else 0.0 }
            if (match.round == finalRound) match.winner?.let { progress[it] = match.round + 1.0 }
        }
        matches.find { it.thirdPlace }?.let { match ->
            match.winner?.let { progress[it] = finalRound - 1 + THIRD }
            match.loser?.let { progress[it] = finalRound - 1 + FOURTH }
        }
        return { progress[it] ?: 0.0 }
    }

    private companion object {
        const val HALF = 0.5
        const val THIRD = 0.2
        const val FOURTH = 0.1
    }
}

/** The year used for age categories: the start date, else the year the tournament was created. */
fun tournamentYear(state: TournamentState): Int = state.config.startDate?.take(4)?.toIntOrNull()
    ?: java.util.Calendar.getInstance().apply { timeInMillis = state.auditLog.firstOrNull()?.at ?: System.currentTimeMillis() }
        .get(java.util.Calendar.YEAR)

/** At least log2(players) + 1 (PRD F2.F). */
fun suggestedSwissRounds(players: Int): Int = if (players < 2) 1 else 32 - (players - 1).countLeadingZeroBits() + 1

/** Whether correcting a result of [round] leaves later pairings made with the old one (PRD F2.16). */
fun laterRoundsUseResult(state: TournamentState, round: Int): Boolean =
    (state.config.system == PairingSystemId.SWISS_DUTCH || state.config.system == PairingSystemId.SWISS_BAKU) && state.rounds.size > round
