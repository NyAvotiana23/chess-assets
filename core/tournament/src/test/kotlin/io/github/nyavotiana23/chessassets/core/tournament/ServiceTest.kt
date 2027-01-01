package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ServiceTest {
    private val players = (1..9).map { player("p$it", 2000 - it) }

    private fun swiss(rounds: Int = 5) = Table(TournamentConfig(rounds = rounds, topSeedColor = ColorChoice.WHITE), players)

    @Test
    fun seedingDuplicatesAndDraftEdits() = runTest {
        val table = Table(TournamentConfig())
        table.ok(TournamentCommand.AddPlayer(player("Zed")))
        table.ok(TournamentCommand.AddPlayer(player("Low", 1200)))
        table.ok(TournamentCommand.AddPlayer(player("High", 2200)))
        table.ok(TournamentCommand.AddPlayer(player("Abel")))
        assertEquals(listOf("High", "Low", "Abel", "Zed"), table.state.seeding.map { it.value })

        val twin = player("zed").copy(id = PlayerId("other"))
        assertIs<DomainError.DuplicatePlayer>(table.error(TournamentCommand.AddPlayer(twin)))
        table.ok(TournamentCommand.AddPlayer(twin, allowDuplicate = true))
        table.ok(TournamentCommand.RemovePlayer(twin.id))
        table.ok(TournamentCommand.UpdatePlayer(player("Low", 2500)))
        assertEquals("Low", table.state.seeding.first().value)
        table.ok(TournamentCommand.ReorderSeeding(table.state.seeding.reversed()))
        assertEquals("Low", table.state.seeding.last().value)
    }

    @Test
    fun fiveRoundSwiss() = runTest {
        val table = swiss()
        repeat(5) {
            table.ok(TournamentCommand.PairNextRound)
            val error = table.error(TournamentCommand.PairNextRound)
            assertIs<DomainError.RoundIncomplete>(error)
            assertEquals(listOf(1, 2, 3, 4), error.boards)
            table.finishRound()
        }
        assertEquals(DomainError.NoMoreRounds, table.error(TournamentCommand.PairNextRound))
        table.ok(TournamentCommand.Finish)

        assertEquals(TournamentStatus.FINISHED, table.state.status)
        assertEquals(50, StandingsCalculator().standings(table.state).sumOf { it.points.halfPoints })
        assertEquals(table.state, replay(table.id, table.repository.events(table.id)))
        assertTrue(table.state.auditLog.size > 25)
    }

    @Test
    fun settingsAreLockedOnceRoundOneIsPaired() = runTest {
        val table = swiss()
        table.ok(TournamentCommand.PairNextRound)
        val config = table.state.config

        table.ok(TournamentCommand.ChangeSettings(config.copy(name = "New", rounds = 7, tiebreaks = listOf(TiebreakCode.BUCHHOLZ))))
        val locked = table.error(TournamentCommand.ChangeSettings(table.state.config.copy(system = PairingSystemId.KNOCKOUT)))
        assertEquals(DomainError.SettingLocked("system"), locked)
        assertIs<DomainError.InvalidCommand>(table.error(TournamentCommand.AddPlayer(player("late"))))
        assertIs<DomainError.InvalidCommand>(table.error(TournamentCommand.RemovePlayer(PlayerId("p1"))))
    }

    @Test
    fun unpairOnlyWithoutResults() = runTest {
        val table = swiss()
        table.ok(TournamentCommand.PairNextRound)
        table.ok(TournamentCommand.UnpairLastRound)
        assertTrue(table.state.rounds.isEmpty())
        table.ok(TournamentCommand.PairNextRound)
        table.ok(TournamentCommand.RecordResult(1, 1, GameResult.DRAW))
        assertEquals(DomainError.ResultsAlreadyEntered(1), table.error(TournamentCommand.UnpairLastRound))
        table.ok(TournamentCommand.RecordResult(1, 1, null))
        table.ok(TournamentCommand.UnpairLastRound)
    }

    @Test
    fun forfeitsWithdrawalsByesAndLateEntries() = runTest {
        val table = swiss()
        table.ok(TournamentCommand.RequestBye(PlayerId("p9"), 1))
        table.ok(TournamentCommand.PairNextRound)
        val round = table.state.rounds.single()
        assertEquals(listOf(ByeKind.REQUESTED), round.byes.map { it.kind })
        assertEquals(4, round.boards.size)

        val forfeit = table.ok(TournamentCommand.RecordResult(1, 1, GameResult.WHITE_FORFEIT_WIN))
        assertEquals(listOf(round.boards[0].black), forfeit.suggestWithdrawal)
        table.ok(TournamentCommand.Withdraw(round.boards[0].black, 2))
        table.ok(TournamentCommand.AddLateEntry(player("late", 1000), Score.HALF))
        table.finishRound()
        assertEquals(Score.HALF, StandingsCalculator().standings(table.state).first { it.player.lastName == "late" }.points)

        table.ok(TournamentCommand.PairNextRound)
        val last = table.state.rounds.last()
        val paired = last.boards.flatMap { listOf(it.white, it.black) } + last.byes.map { it.player }
        assertTrue(round.boards[0].black !in paired)
        assertTrue(PlayerId("late") in paired)
        assertTrue(laterRoundsUseResult(table.state, 1))
    }

    @Test
    fun manualEditsWarnBeforeBreakingRules() = runTest {
        val table = swiss()
        table.ok(TournamentCommand.PairNextRound)
        table.finishRound()
        table.ok(TournamentCommand.PairNextRound)

        // The neighbour engine repeats the pairings of round 1; swapping colours of board 1 is legal.
        table.ok(TournamentCommand.EditPairing(2, PairingEdit.SwapColours(1), confirmed = true))
        val pair = PairingEdit.PairPlayers(PlayerId("p1"), PlayerId("p2"))
        val error = table.error(TournamentCommand.EditPairing(2, PairingEdit.PairPlayers(PlayerId("p4"), PlayerId("p3"))))
        assertEquals(DomainError.NeedsConfirmation(listOf(PairingWarning.ALREADY_PLAYED)), error)
        table.ok(TournamentCommand.EditPairing(2, pair, confirmed = true))

        table.ok(TournamentCommand.EditPairing(2, PairingEdit.SwapPlayers(PlayerId("p1"), PlayerId("p9")), confirmed = true))
        val round = table.state.rounds.last()
        val everyone = round.boards.flatMap { listOf(it.white, it.black) } + round.byes.map { it.player }
        assertEquals(9, everyone.toSet().size)
        assertEquals(9, everyone.size)
    }

    @Test
    fun withdrawalInARoundRobinDropsTheUnplayedGames() = runTest {
        val table = Table(TournamentConfig(system = PairingSystemId.ROUND_ROBIN), players.take(4))
        table.ok(TournamentCommand.Start)
        table.ok(TournamentCommand.Withdraw(PlayerId("p4"), 2))

        assertEquals(listOf(2, 1, 1), table.state.rounds.map { it.boards.size })
        assertEquals(DomainError.NoMoreRounds, table.error(TournamentCommand.PairNextRound))

        table.ok(TournamentCommand.UnpairLastRound)
        table.ok(TournamentCommand.Start)
        assertEquals(listOf(2, 2, 2), table.state.rounds.map { it.boards.size })
        table.ok(TournamentCommand.Withdraw(PlayerId("p4"), 1))
    }

    @Test
    fun removedPlayerLosesTheRequestedBye() = runTest {
        val table = swiss()
        table.ok(TournamentCommand.RequestBye(PlayerId("p9"), 1))
        table.ok(TournamentCommand.RemovePlayer(PlayerId("p9")))
        table.ok(TournamentCommand.PairNextRound)
        assertTrue(table.state.rounds.single().byes.isEmpty())
    }

    @Test
    fun duplicateKeepsPlayersAndSettings() = runTest {
        val table = swiss()
        table.ok(TournamentCommand.PairNextRound)
        val copy = table.service.duplicate(table.id)
        val state = replay(copy, table.repository.events(copy))

        assertEquals(table.state.config, state.config)
        assertEquals(table.state.seeding, state.seeding)
        assertEquals(TournamentStatus.DRAFT, state.status)
    }
}
