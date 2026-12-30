package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Title
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class TrfTest {
    private val players = listOf(
        player("Carlsen", 2830, birthYear = 1990).copy(firstName = "Magnus", title = Title.GM, fideId = 1503014),
        player("Polgar", 2700, Gender.FEMALE),
        player("Rakoto", 1800),
        player("Rabe", 1700),
        player("Sans", null),
    )

    @Test
    fun roundTrip() = runTest {
        val table = Table(TournamentConfig(name = "Open de Tana", location = "Antananarivo", rounds = 4), players)
        table.ok(TournamentCommand.PairNextRound)
        table.finishRound(GameResult.DRAW)
        table.ok(TournamentCommand.PairNextRound)
        table.ok(TournamentCommand.RecordResult(2, 1, GameResult.DOUBLE_FORFEIT))
        table.ok(TournamentCommand.RecordResult(2, 2, GameResult.BLACK_FORFEIT_WIN))
        table.ok(TournamentCommand.RequestBye(PlayerId("Sans"), 3))
        table.ok(TournamentCommand.Withdraw(PlayerId("Rabe"), 3))

        val text = TrfWriter.write(table.state)
        val read = TrfReader.read(text)

        val names = read.players.associate { it.id to it.lastName }
        assertEquals(players.map { it.copy(id = PlayerId(""), club = null) }.map { it.lastName }, read.players.map { it.lastName })
        assertEquals(players[0].copy(id = PlayerId("p1")), read.players[0])
        assertEquals(
            table.state.rounds.map { round -> round.boards.map { Triple(it.white.value, it.black.value, it.result) } },
            read.rounds.map { round -> round.boards.map { Triple(names[it.white], names[it.black], it.result) } },
        )
        assertEquals(listOf("Sans"), read.requestedByes.getValue(3).map { names[it] })
        assertEquals(mapOf<String?, Int>("Rabe" to 3), read.withdrawals.mapKeys { names[it.key] })
        assertEquals("Open de Tana", read.config.name)
        assertEquals(4, read.config.rounds)
        assertEquals(table.state.initialColor, read.initialColor)

        val imported = table.service.importTrf(text)
        val state = replay(imported, table.repository.events(imported))
        assertEquals(text, TrfWriter.write(state))
    }

    @Test
    fun columnsFollowTheSpecification() = runTest {
        val table = Table(TournamentConfig(), players)
        table.ok(TournamentCommand.PairNextRound)
        val line = TrfWriter.write(table.state).lines().first { it.startsWith("001") }

        assertEquals(" GM", line.substring(10, 13))
        assertEquals("Carlsen, Magnus", line.substring(14, 47).trim())
        assertEquals("2830", line.substring(48, 52))
        assertEquals("1503014", line.substring(57, 68).trim())
        assertEquals("1990/00/00", line.substring(69, 79))
        assertEquals("   2", line.substring(91, 95))
    }

    @Test
    fun bakuAccelerationAddsVirtualPointsToTheTopHalf() = runTest {
        val table = Table(TournamentConfig(system = PairingSystemId.SWISS_BAKU, rounds = 5), (1..8).map { player("p$it", 2000 - it) })
        table.ok(TournamentCommand.PairNextRound)
        val trf = TrfWriter.write(table.state, 2)

        assertEquals((1..4).map { "XXA    $it  1.0  0.5" }, trf.lines().filter { it.startsWith("XXA") })
        assertTrue(StandingsCalculator().standings(table.state).all { it.points == Score.ZERO })
    }

    @Test
    fun unreadableFilesAreRefused() {
        assertFailsWith<IllegalArgumentException> { TrfReader.read("hello") }
        assertFailsWith<IllegalArgumentException> { TrfReader.read("001    1      " + " ".repeat(77) + "  2 w 1") }
    }

    @Test
    fun csvImportAndExport() = runTest {
        val read = Csv.readPlayers("Last name;First name;Gender;Elo;Club;FIDE ID\nDoe;Jane;f;1500;\"Club; A\";123\nSolo")
        assertEquals(listOf("Doe", "Solo"), read.map { it.lastName })
        assertEquals("Club; A", read[0].club)
        assertEquals(null, read[1].rating)
        assertFailsWith<IllegalArgumentException> { Csv.readPlayers("Doe,Jane,f,abc") }

        val table = Table(TournamentConfig(), listOf(player("=HYPERLINK(1)", 1500), player("B")))
        val csv = Csv.writeStandings(StandingsCalculator().standings(table.state), table.state.config.tiebreaks)
        assertTrue("'=HYPERLINK(1)" in csv)
        assertTrue(csv.startsWith("Rank,Last name,First name,Rating,Club,Points,BH-C1,BH,DE,WIN,Games"))
    }
}
