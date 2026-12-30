package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Side

const val THIRD_PLACE_ID = "3P"

/** Seeds in bracket order: consecutive pairs meet in round 1, seeds 1 and 2 only in the final. */
fun bracketOrder(size: Int): List<Int> {
    var order = listOf(1)
    while (order.size < size) {
        val sum = order.size * 2 + 1
        order = order.flatMap { listOf(it, sum - it) }
    }
    return order
}

/** The whole bracket; top seeds get the byes of round 1 (PRD F2.35). */
fun knockoutBracket(seeding: List<PlayerId>, settings: KnockoutSettings): List<KnockoutMatch> {
    require(seeding.size >= 2)
    var size = 2
    var roundCount = 1
    while (size < seeding.size) {
        size *= 2
        roundCount++
    }
    val order = bracketOrder(size)
    val first = (0 until size / 2).map { slot ->
        val (a, b) = listOf(order[2 * slot], order[2 * slot + 1]).sorted()
        KnockoutMatch("R1M$slot", 1, slot, seeding[a - 1], seeding.getOrNull(b - 1))
    }
    val later = (2..roundCount).flatMap { round -> (0 until (size shr round)).map { KnockoutMatch("R${round}M$it", round, it) } }
    val third = if (settings.thirdPlaceMatch && seeding.size >= 4) {
        listOf(KnockoutMatch(THIRD_PLACE_ID, roundCount, 1, thirdPlace = true))
    } else {
        emptyList()
    }
    return advanceBracket(first + later + third, seeding, emptySet(), settings)
}

/** Fills each match from the results of the previous round and decides what is decidable. Pure. */
internal fun advanceBracket(
    matches: List<KnockoutMatch>,
    seeding: List<PlayerId>,
    withdrawn: Set<PlayerId>,
    settings: KnockoutSettings,
): List<KnockoutMatch> {
    val byPosition = mutableMapOf<Pair<Int, Int>, KnockoutMatch>()
    val rank = seeding.withIndex().associate { it.value to it.index }
    // Rounds in order, so feeders are resolved first.
    val resolved = matches.sortedWith(compareBy({ it.round }, { it.thirdPlace })).map { match ->
        val players = if (match.round == 1) {
            listOfNotNull(match.playerA, match.playerB)
        } else {
            val feeders = if (match.thirdPlace) listOf(0, 1) else listOf(2 * match.slot, 2 * match.slot + 1)
            feeders.mapNotNull { slot ->
                val feeder = byPosition[match.round - 1 to slot]
                if (match.thirdPlace) feeder?.loser else feeder?.winner
            }.sortedBy { rank[it] }
        }
        val a = players.getOrNull(0)
        val b = players.getOrNull(1)
        val games = if (a == match.playerA && b == match.playerB) match.games else emptyList()
        val updated = match.copy(playerA = a, playerB = b, games = games, winner = null)
        val winner = when {
            match.round == 1 && b == null -> a
            a == null || b == null -> null
            else -> decidedWinner(updated, settings) ?: when {
                a in withdrawn && b !in withdrawn -> b
                b in withdrawn && a !in withdrawn -> a
                else -> null
            }
        }
        updated.copy(winner = winner).also { if (!it.thirdPlace) byPosition[it.round to it.slot] = it }
    }
    val order = matches.withIndex().associate { it.value.id to it.index }
    return resolved.sortedBy { order[it.id] }
}

val KnockoutMatch.loser: PlayerId?
    get() = when {
        winner == null -> null
        winner == playerA -> playerB
        else -> playerA
    }

/** Stage [stage] of a match: 0 = the regular games; past the configured stages the last one repeats. */
fun knockoutStage(settings: KnockoutSettings, round: Int, stage: Int): TiebreakStage = when {
    stage == 0 -> TiebreakStage.Games(settings.gamesIn(round), 0, 0)
    else -> settings.tiebreakStages.getOrNull(stage - 1) ?: settings.tiebreakStages.lastOrNull() ?: TiebreakStage.Games(2, 0, 0)
}

private val TiebreakStage.length: Int
    get() = when (this) {
        is TiebreakStage.Games -> games
        is TiebreakStage.Armageddon -> 1
    }

private class MatchProgress(val winner: PlayerId?, val nextStage: Int, val gamesUsed: Int)

private fun progress(match: KnockoutMatch, settings: KnockoutSettings): MatchProgress {
    var stage = 0
    var inStage = 0
    var lead = 0 // half points in favour of playerA
    match.games.forEachIndexed { index, game ->
        val current = knockoutStage(settings, match.round, stage)
        val whiteLead = when (game.result) {
            GameResult.WHITE_WINS, GameResult.WHITE_FORFEIT_WIN -> 2
            GameResult.BLACK_WINS, GameResult.BLACK_FORFEIT_WIN -> -2
            else -> 0
        }
        lead += if (game.white == match.playerA) whiteLead else -whiteLead
        inStage++
        val remaining = current.length - inStage
        val winner = when {
            // A draw qualifies Black.
            current is TiebreakStage.Armageddon && game.result == GameResult.DRAW && lead == 0 -> game.black
            lead > 2 * remaining -> match.playerA
            -lead > 2 * remaining -> match.playerB
            else -> null
        }
        if (winner != null) return MatchProgress(winner, stage, index + 1)
        if (remaining == 0) {
            stage++
            inStage = 0
        }
    }
    return MatchProgress(null, stage, match.games.size)
}

private fun decidedWinner(match: KnockoutMatch, settings: KnockoutSettings): PlayerId? = progress(match, settings).winner

/** Drops the games played after the match was already decided (after a correction). */
internal fun trimmedGames(match: KnockoutMatch, settings: KnockoutSettings): List<KnockoutGame> =
    match.games.take(progress(match, settings).gamesUsed)

/** The game to play next, or null when the match is decided or a player is still unknown. */
fun knockoutNextGame(match: KnockoutMatch, settings: KnockoutSettings, higherSeedColor: Side): KnockoutGame? {
    val a = match.playerA ?: return null
    val b = match.playerB ?: return null
    if (match.winner != null) return null
    val index = match.games.size
    val aIsWhite = (index % 2 == 0) == (higherSeedColor == Side.WHITE)
    return KnockoutGame(index, if (aIsWhite) a else b, if (aIsWhite) b else a, progress(match, settings).nextStage)
}

class KnockoutPairing : PairingSystem {
    override val id = PairingSystemId.KNOCKOUT

    override suspend fun pair(state: TournamentState): PairingOutcome =
        PairingOutcome.Paired(emptyList(), knockoutBracket(state.seeding, state.config.knockout))
}
