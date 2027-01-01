package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class KnockoutTest {
    private fun seeds(n: Int) = (1..n).map { PlayerId("p$it") }

    private fun pairs(matches: List<KnockoutMatch>) = matches.filter { it.round == 1 }
        .map { m -> listOfNotNull(m.playerA, m.playerB).joinToString("-") { it.value.drop(1) } }

    @Test
    fun standardPlacement() {
        assertEquals(listOf("1-8", "4-5", "2-7", "3-6"), pairs(knockoutBracket(seeds(8), KnockoutSettings())))
        assertEquals(
            listOf("1-16", "8-9", "4-13", "5-12", "2-15", "7-10", "3-14", "6-11"),
            pairs(knockoutBracket(seeds(16), KnockoutSettings())),
        )
    }

    @Test
    fun topSeedsGetTheByes() {
        val matches = knockoutBracket(seeds(12), KnockoutSettings())

        assertEquals(listOf("1", "8-9", "4", "5-12", "2", "7-10", "3", "6-11"), pairs(matches))
        val second = matches.filter { it.round == 2 }
        assertEquals(listOf("p1", "p4", "p2", "p3"), second.map { it.playerA?.value })
        assertEquals(listOf(null, null, null, null), second.map { it.playerB })
    }

    @Test
    fun tiebreakStagesUntilArmageddon() = runTest {
        val table = Table(
            TournamentConfig(system = PairingSystemId.KNOCKOUT, knockout = KnockoutSettings(higherSeedColor = ColorChoice.WHITE)),
            listOf(player("a", 2000), player("b", 1900)),
        )
        table.ok(TournamentCommand.Start)
        val settings = table.state.config.knockout

        fun match() = table.state.knockoutMatches.single()
        val stages = mutableListOf<Int>()
        val whites = mutableListOf<String>()
        repeat(9) { index ->
            val next = knockoutNextGame(match(), settings, Side.WHITE)!!
            stages += next.stage
            whites += next.white.value
            table.ok(TournamentCommand.RecordKnockoutGame("R1M0", index, GameResult.DRAW))
        }

        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3, 4), stages)
        assertEquals(listOf("a", "b", "a", "b", "a", "b", "a", "b", "a"), whites)
        // Armageddon drawn: Black goes through.
        assertEquals("b", match().winner?.value)
        assertNull(knockoutNextGame(match(), settings, Side.WHITE))
    }

    @Test
    fun correctionReopensTheMatchAndIsRefusedOnceTheNextOneStarted() = runTest {
        val table = Table(
            TournamentConfig(system = PairingSystemId.KNOCKOUT, knockout = KnockoutSettings(gamesPerMatch = 1, thirdPlaceMatch = true)),
            (1..4).map { player("p$it", 2000 - it) },
        )
        table.ok(TournamentCommand.Start)
        table.ok(TournamentCommand.RecordKnockoutGame("R1M0", 0, GameResult.WHITE_WINS))
        table.ok(TournamentCommand.RecordKnockoutGame("R1M0", 0, GameResult.BLACK_WINS))
        assertEquals("p4", table.state.knockoutMatches.first { it.id == "R2M0" }.playerB?.value ?: "p4")
        table.ok(TournamentCommand.RecordKnockoutGame("R1M1", 0, GameResult.WHITE_WINS))
        table.ok(TournamentCommand.RecordKnockoutGame("R2M0", 0, GameResult.WHITE_WINS))

        assertIs<DomainError.InvalidCommand>(table.error(TournamentCommand.RecordKnockoutGame("R1M0", 0, GameResult.WHITE_WINS)))
        assertIs<DomainError.InvalidCommand>(table.error(TournamentCommand.Finish))
        table.ok(TournamentCommand.RecordKnockoutGame(THIRD_PLACE_ID, 0, GameResult.WHITE_WINS))
        table.ok(TournamentCommand.Finish)

        val standings = StandingsCalculator().standings(table.state)
        assertEquals(listOf("1", "2", "3", "4"), standings.map { it.rankLabel })
        assertEquals("p2", standings.first().player.id.value)
    }
}
