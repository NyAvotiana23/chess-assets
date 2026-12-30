package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score

/**
 * FIDE Berger table (C.05 annex 1) for an even number [n] of players, numbered from 1:
 * rounds of (white, black), board 1 being the pairing of player [n].
 */
fun bergerTable(n: Int): List<List<Pair<Int, Int>>> {
    require(n >= 2 && n % 2 == 0) { "n must be even" }
    val m = n - 1
    return (1..m).map { round ->
        val odd = round % 2 == 1
        // Opponent of player n in this round.
        val k = if (odd) (round + 1) / 2 else n / 2 + round / 2
        val first = if (odd) k to n else n to k
        listOf(first) + (1 until n / 2).map { Math.floorMod(k + it - 1, m) + 1 to Math.floorMod(k - it - 1, m) + 1 }
    }
}

private fun roundRobinRounds(seeding: List<PlayerId>): List<Round> {
    val size = seeding.size + seeding.size % 2
    return bergerTable(size).mapIndexed { index, pairs ->
        val boards = mutableListOf<Board>()
        val byes = mutableListOf<Bye>()
        for ((white, black) in pairs) {
            val w = seeding.getOrNull(white - 1)
            val b = seeding.getOrNull(black - 1)
            if (w != null && b != null) {
                boards += Board(boards.size + 1, w, b)
            } else {
                // Resting in a round robin scores nothing.
                byes += Bye((w ?: b)!!, ByeKind.PAIRING_ALLOCATED, Score.ZERO)
            }
        }
        Round(index + 1, boards, byes)
    }
}

class RoundRobinPairing : PairingSystem {
    override val id = PairingSystemId.ROUND_ROBIN

    override suspend fun pair(state: TournamentState): PairingOutcome = PairingOutcome.Paired(roundRobinRounds(state.seeding))
}

/** The second cycle repeats the first with colours reversed. */
class DoubleRoundRobinPairing : PairingSystem {
    override val id = PairingSystemId.DOUBLE_ROUND_ROBIN

    override suspend fun pair(state: TournamentState): PairingOutcome {
        val first = roundRobinRounds(state.seeding)
        val second = first.map { round ->
            round.copy(number = round.number + first.size, boards = round.boards.map { it.copy(white = it.black, black = it.white) })
        }
        return PairingOutcome.Paired(first + second)
    }
}
