package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.roundToInt

/*
 * FIDE C.07 tiebreaks. Unplayed rounds follow article 16 in Swiss tournaments (dummy opponent) and
 * article 15.2 in round robins (forfeits count as games, resting rounds are ignored).
 */

/** The tiebreak of a configured code. */
fun tiebreakFor(code: TiebreakCode): Tiebreak = when (code) {
    TiebreakCode.DIRECT_ENCOUNTER -> DirectEncounter
    TiebreakCode.BUCHHOLZ -> Buchholz(code, cutLow = 0, cutHigh = 0)
    TiebreakCode.BUCHHOLZ_CUT_1 -> Buchholz(code, cutLow = 1, cutHigh = 0)
    TiebreakCode.BUCHHOLZ_CUT_2 -> Buchholz(code, cutLow = 2, cutHigh = 0)
    TiebreakCode.MEDIAN_BUCHHOLZ -> Buchholz(code, cutLow = 1, cutHigh = 1)
    TiebreakCode.SONNEBORN_BERGER -> SonnebornBerger
    TiebreakCode.KOYA -> Koya
    TiebreakCode.WINS -> Wins
    TiebreakCode.GAMES_WON -> CountRounds(code) { it.kind == EntryKind.GAME && it.isWin() }
    TiebreakCode.GAMES_WITH_BLACK -> CountRounds(code) { it.kind == EntryKind.GAME && it.entry.color == Side.BLACK }
    TiebreakCode.WINS_WITH_BLACK -> CountRounds(code) { it.kind == EntryKind.GAME && it.entry.color == Side.BLACK && it.isWin() }
    TiebreakCode.AVERAGE_OPPONENT_RATING -> AverageOpponentRating
    TiebreakCode.PERFORMANCE_RATING -> PerformanceRating
    TiebreakCode.PROGRESSIVE -> Progressive
}

private val TournamentState.isRoundRobin: Boolean
    get() = config.system == PairingSystemId.ROUND_ROBIN || config.system == PairingSystemId.DOUBLE_ROUND_ROBIN

private class Played(val entry: RoundEntry, val winHalfPoints: Int) {
    val kind get() = entry.kind

    fun isWin() = winHalfPoints > 0 && entry.points.halfPoints >= winHalfPoints
}

private fun List<RoundEntry>.halfPoints(): Int = sumOf { it.points.halfPoints }

private fun TiebreakContext.entries(): Map<PlayerId, List<RoundEntry>> = state.history(throughRound)

private fun values(map: Map<PlayerId, List<RoundEntry>>, value: (PlayerId, List<RoundEntry>) -> Double) =
    map.mapValues { (id, entries) -> TiebreakValue(value(id, entries)) }

private class CountRounds(code: TiebreakCode, private val counts: (Played) -> Boolean) : Tiebreak {
    override val code = code.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> {
        val win = ctx.state.config.scoring.win.halfPoints
        return values(ctx.entries()) { _, entries -> entries.count { counts(Played(it, win)) }.toDouble() }
    }
}

/** Rounds that earned win points, played or not (art. 7.1). */
private object Wins : Tiebreak {
    override val code = TiebreakCode.WINS.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> {
        val win = ctx.state.config.scoring.win.halfPoints
        return values(ctx.entries()) { _, entries -> entries.count { Played(it, win).isWin() }.toDouble() }
    }
}

/** One opponent (real or dummy) faced in a round: [score] in half points. */
private class Contribution(val score: Int, val entry: RoundEntry)

/**
 * The score of each player as seen by their opponents (art. 16.3): requested byes followed only by
 * voluntary unplayed rounds count as draws.
 */
private fun adjustedScores(state: TournamentState, history: Map<PlayerId, List<RoundEntry>>): Map<PlayerId, Int> =
    history.mapValues { (_, entries) ->
        if (state.isRoundRobin) return@mapValues entries.halfPoints()
        val tail = entries.takeLastWhile { it.kind.isVoluntaryUnplayed }.filter { it.kind != EntryKind.FORFEIT_LOSS }
        entries.halfPoints() - tail.halfPoints() + tail.size * state.config.scoring.draw.halfPoints
    }

private fun contributions(ctx: TiebreakContext): Map<PlayerId, List<Contribution>> {
    val state = ctx.state
    val history = ctx.entries()
    val adjusted = adjustedScores(state, history)
    val rounds = maxOf(state.config.rounds, ctx.throughRound)
    val dummyCap = state.config.scoring.draw.halfPoints * rounds
    return history.mapValues { (_, entries) ->
        val own = entries.halfPoints()
        entries.mapNotNull { entry ->
            val opponent = entry.opponent?.let { adjusted[it] }
            val score = when {
                entry.kind == EntryKind.GAME -> opponent
                entry.kind == EntryKind.PENDING -> null
                state.isRoundRobin -> opponent
                entry.kind == EntryKind.FORFEIT_WIN || entry.kind == EntryKind.FORFEIT_LOSS -> minOf(own, opponent ?: own)
                else -> minOf(own, dummyCap)
            }
            score?.let { Contribution(it, entry) }
        }
    }
}

private class Buchholz(code: TiebreakCode, private val cutLow: Int, private val cutHigh: Int) : Tiebreak {
    override val code = code.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> = contributions(ctx).mapValues { (_, list) ->
        val rest = list.toMutableList()
        repeat(cutLow) {
            // Art. 16.5: a voluntary unplayed round is cut before the lowest value.
            val voluntary = if (ctx.state.isRoundRobin) emptyList() else rest.filter { it.entry.kind.isVoluntaryUnplayed }
            voluntary.ifEmpty { rest }.minByOrNull { it.score }?.let(rest::remove)
        }
        repeat(cutHigh) { rest.maxByOrNull { it.score }?.let(rest::remove) }
        TiebreakValue(rest.sumOf { it.score } / 2.0)
    }
}

private object SonnebornBerger : Tiebreak {
    override val code = TiebreakCode.SONNEBORN_BERGER.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> =
        contributions(ctx).mapValues { (_, list) -> TiebreakValue(list.sumOf { it.score * it.entry.points.halfPoints } / 4.0) }
}

/** Points against the players who scored at least half of the maximum. */
private object Koya : Tiebreak {
    override val code = TiebreakCode.KOYA.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> {
        val history = ctx.entries()
        val games = history.values.maxOfOrNull { entries -> entries.count { it.opponent != null } } ?: 0
        val half = ctx.state.config.scoring.win.halfPoints * games
        val qualified = history.filterValues { 2 * it.halfPoints() >= half }.keys
        return values(history) { _, entries -> entries.filter { it.opponent in qualified }.halfPoints() / 2.0 }
    }
}

private object Progressive : Tiebreak {
    override val code = TiebreakCode.PROGRESSIVE.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> = values(ctx.entries()) { _, entries ->
        entries.runningFold(0) { total, entry -> total + entry.points.halfPoints }.sum() / 2.0
    }
}

private fun ratedGames(state: TournamentState, entries: List<RoundEntry>): List<Pair<RoundEntry, Int>> =
    entries.filter { it.kind == EntryKind.GAME }.mapNotNull { entry -> state.players[entry.opponent]?.rating?.let { entry to it } }

private object AverageOpponentRating : Tiebreak {
    override val code = TiebreakCode.AVERAGE_OPPONENT_RATING.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> = values(ctx.entries()) { _, entries ->
        val ratings = ratedGames(ctx.state, entries).map { it.second }
        if (ratings.isEmpty()) 0.0 else ratings.average().roundToInt().toDouble()
    }
}

private object PerformanceRating : Tiebreak {
    override val code = TiebreakCode.PERFORMANCE_RATING.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> = values(ctx.entries()) { _, entries ->
        performanceRating(ctx.state, entries)?.toDouble() ?: 0.0
    }
}

/** ARO + dp over the games played against rated opponents, or null without such a game. */
fun performanceRating(state: TournamentState, entries: List<RoundEntry>): Int? {
    val games = ratedGames(state, entries)
    if (games.isEmpty()) return null
    val scoring = state.config.scoring
    val halfPoints = games.sumOf { (entry, _) ->
        when (entry.points) {
            scoring.win -> 2
            scoring.draw -> 1
            else -> 0
        }.toInt()
    }
    // Fraction in percent, rounded half up.
    val percent = (halfPoints * 100 + games.size) / (2 * games.size)
    val average = games.map { it.second }.average().roundToInt()
    return average + if (percent >= 50) DP[percent - 50] else -DP[50 - percent]
}

/** FIDE rating regulations: rating difference for a fractional score of 0.50 to 1.00. */
private val DP = intArrayOf(
    0, 7, 14, 21, 29, 36, 43, 50, 57, 65, 72, 80, 87, 95, 102, 110, 117, 125, 133, 141, 149, 158, 166, 175, 184, 193,
    202, 211, 220, 230, 240, 251, 262, 273, 284, 296, 309, 322, 336, 351, 366, 383, 401, 422, 444, 470, 501, 538, 589,
    677, 800,
)

/**
 * Art. 6: points scored among [TiebreakContext.tied]. When they did not all meet, only players who
 * would stay ahead whatever the missing results (Swiss, art. 6.3) are separated.
 */
private object DirectEncounter : Tiebreak {
    override val code = TiebreakCode.DIRECT_ENCOUNTER.code

    override fun compute(ctx: TiebreakContext): Map<PlayerId, TiebreakValue> {
        val history = ctx.entries()
        val roundRobin = ctx.state.isRoundRobin
        val group = ctx.tied
        val meetings = group.associateWith { id ->
            history[id].orEmpty()
                .filter { it.kind == EntryKind.GAME || (roundRobin && it.kind != EntryKind.PENDING) }
                .filter { it.opponent in group }
                .groupBy { it.opponent!! }
        }
        // Several meetings count as their average.
        val score = meetings.mapValues { (_, byOpponent) -> byOpponent.values.sumOf { it.halfPoints() / 2.0 / it.size } }
        if (meetings.values.all { it.size == group.size - 1 }) return score.mapValues { TiebreakValue(it.value) }
        if (roundRobin) return group.associateWith { TiebreakValue(0.0) }

        val win = ctx.state.config.scoring.win.toPoints()
        fun best(id: PlayerId) = score.getValue(id) + win * (group.size - 1 - meetings.getValue(id).size)
        val remaining = group.toMutableList()
        val leaders = mutableListOf<PlayerId>()
        while (remaining.size > 1) {
            val leader = remaining.find { p -> remaining.all { q -> p == q || score.getValue(p) > best(q) } } ?: break
            remaining -= leader
            leaders += leader
        }
        val floor = remaining.minOfOrNull { score.getValue(it) } ?: 0.0
        return group.associateWith { TiebreakValue(if (it in leaders) score.getValue(it) else floor) }
    }
}
