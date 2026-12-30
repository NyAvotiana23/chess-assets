package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Score
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class RoundRobinTest {
    /** FIDE C.05 annex 1, copied from the published tables. */
    private val tables = mapOf(
        4 to listOf("1-4 2-3", "4-3 1-2", "2-4 3-1"),
        6 to listOf("1-6 2-5 3-4", "6-4 5-3 1-2", "2-6 3-1 4-5", "6-5 1-4 2-3", "3-6 4-2 5-1"),
        8 to listOf(
            "1-8 2-7 3-6 4-5",
            "8-5 6-4 7-3 1-2",
            "2-8 3-1 4-7 5-6",
            "8-6 7-5 1-4 2-3",
            "3-8 4-2 5-1 6-7",
            "8-7 1-6 2-5 3-4",
            "4-8 5-3 6-2 7-1",
        ),
        10 to listOf(
            "1-10 2-9 3-8 4-7 5-6",
            "10-6 7-5 8-4 9-3 1-2",
            "2-10 3-1 4-9 5-8 6-7",
            "10-7 8-6 9-5 1-4 2-3",
            "3-10 4-2 5-1 6-9 7-8",
            "10-8 9-7 1-6 2-5 3-4",
            "4-10 5-3 6-2 7-1 8-9",
            "10-9 1-8 2-7 3-6 4-5",
            "5-10 6-4 7-3 8-2 9-1",
        ),
    )

    @Test
    fun matchesThePublishedBergerTables() {
        for ((n, expected) in tables) {
            val actual = bergerTable(n).map { round -> round.joinToString(" ") { "${it.first}-${it.second}" } }
            assertEquals(expected, actual, "table for $n players")
        }
    }

    @Test
    fun everyoneMeetsOnceWithBalancedColours() {
        for (n in 4..16 step 2) {
            val games = bergerTable(n).flatten()
            assertEquals(n * (n - 1) / 2, games.map { setOf(it.first, it.second) }.toSet().size)
            for (player in 1..n) {
                val balance = games.count { it.first == player } - games.count { it.second == player }
                assert(balance in -1..1) { "player $player of $n has colour balance $balance" }
            }
        }
    }

    @Test
    fun oddNumberRestsOnePlayerPerRoundWithoutPoints() = runTest {
        val table = Table(TournamentConfig(system = PairingSystemId.ROUND_ROBIN), (1..5).map { player("p$it", 2000 - it) })
        table.ok(TournamentCommand.Start)

        assertEquals(5, table.state.config.rounds)
        assertEquals(5, table.state.rounds.size)
        val byes = table.state.rounds.flatMap { it.byes }
        assertEquals(5, byes.map { it.player }.toSet().size)
        assertEquals(setOf(Score.ZERO), byes.map { it.points }.toSet())
    }

    @Test
    fun doubleRoundRobinReversesColours() = runTest {
        val table = Table(TournamentConfig(system = PairingSystemId.DOUBLE_ROUND_ROBIN), (1..4).map { player("p$it", 2000 - it) })
        table.ok(TournamentCommand.Start)

        val rounds = table.state.rounds
        assertEquals(6, rounds.size)
        assertEquals(
            rounds.take(3).flatMap { it.boards }.map { it.white to it.black },
            rounds.drop(3).flatMap { it.boards }.map { it.black to it.white },
        )
    }
}
