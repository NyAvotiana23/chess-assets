package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.DutchPairingEngine
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentConfig
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.core.tournament.replay
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncProtocolTest {
    private val radio = FakeRadio()

    private inner class Device(scope: TestScope, val name: String) {
        val transport = radio.Phone(name)
        val tournaments = FakeTournaments()
        val games = FakeGames()
        val service = TournamentService(tournaments, noDutch, { 1000 })
        val session = SyncSession(
            transport,
            tournaments,
            service,
            games,
            kotlinx.coroutines.CoroutineScope(scope.backgroundScope.coroutineContext),
            name,
        )
        val state get() = session.state.value

        suspend fun log(id: TournamentId) = tournaments.events(id)

        suspend fun results(id: TournamentId) = replay(id, log(id)).rounds.first().boards.map { it.result }
    }

    private fun syncTest(block: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { block() }

    private suspend fun roundRobin(host: Device): TournamentId {
        val id = host.service.create(TournamentConfig(name = "Open", system = PairingSystemId.ROUND_ROBIN))
        repeat(4) {
            host.service.execute(id, TournamentCommand.AddPlayer(Player(PlayerId("p$it"), "Player$it", "A", Gender.OTHER)))
        }
        host.service.execute(id, TournamentCommand.Start)
        return id
    }

    private fun TestScope.join(host: Device, guest: Device, role: GuestRole) {
        guest.session.join(host.state.qr!!)
        advanceUntilIdle()
        val pending = host.state.guests.single { it.name.startsWith(guest.name) }
        host.session.accept(pending.peer, role)
        advanceUntilIdle()
    }

    @Test
    fun guestsJoinWithTheTokenAndReceiveDeltas() = syncTest {
        val host = Device(this, "host")
        val id = roundRobin(host)
        host.session.host(id, "Open")
        val first = Device(this, "first")
        val second = Device(this, "second")

        first.session.join(host.state.qr!!)
        advanceUntilIdle()
        assertEquals(LinkStatus.WAITING_APPROVAL, first.state.status)
        assertEquals(emptyList(), first.log(id))
        host.session.accept(host.state.guests.single().peer, GuestRole.VIEWER)
        advanceUntilIdle()
        join(host, second, GuestRole.VIEWER)
        assertEquals(host.log(id), first.log(id))
        assertEquals(host.log(id), second.log(id))
        assertTrue(first.state.synced)

        host.service.execute(id, TournamentCommand.RecordResult(1, 1, GameResult.DRAW))
        advanceUntilIdle()
        assertEquals(host.log(id), first.log(id))
        assertEquals(host.log(id), second.log(id))
    }

    @Test
    fun aWrongTokenIsDisconnected() = syncTest {
        val host = Device(this, "host")
        val id = roundRobin(host)
        host.session.host(id, "Open")
        val intruder = Device(this, "intruder")
        intruder.session.join(host.state.qr!!.copy(token = "guess"))
        advanceUntilIdle()
        repeat(2) {
            intruder.transport.dial(host.state.qr!!)
            advanceUntilIdle()
        }
        assertEquals(emptyList(), host.state.guests)
        assertEquals(LinkStatus.REJECTED, intruder.state.status)
        assertEquals(emptyList(), intruder.log(id))
    }

    @Test
    fun aReconnectionResumesFromTheLastEventAndRepairsADifferentCopy() = syncTest {
        val host = Device(this, "host")
        val id = roundRobin(host)
        host.session.host(id, "Open")
        val guest = Device(this, "guest")
        join(host, guest, GuestRole.DEPUTY)

        guest.transport.drop()
        advanceUntilIdle()
        assertEquals(LinkStatus.RECONNECTING, guest.state.status)
        host.service.execute(id, TournamentCommand.RecordResult(1, 1, GameResult.DRAW))
        // Something written on the guest while away must not survive.
        guest.service.execute(id, TournamentCommand.RecordResult(1, 2, GameResult.BLACK_WINS))
        guest.transport.dial(host.state.qr!!)
        advanceUntilIdle()

        assertEquals(LinkStatus.CONNECTED, guest.state.status)
        assertEquals(GuestRole.DEPUTY, host.state.guests.single().role)
        assertEquals(host.log(id), guest.log(id))
    }

    @Test
    fun aDeputyProposalIsAcceptedRejectedOrAutoAccepted() = syncTest {
        val host = Device(this, "host")
        val id = roundRobin(host)
        host.session.host(id, "Open")
        val viewer = Device(this, "viewer")
        join(host, viewer, GuestRole.VIEWER)
        assertFalse(viewer.session.proposeResult(GameSlot(1, 1), GameResult.DRAW))
        val deputy = Device(this, "deputy")
        join(host, deputy, GuestRole.DEPUTY)

        assertTrue(deputy.session.proposeResult(GameSlot(1, 1), GameResult.WHITE_WINS))
        advanceUntilIdle()
        host.session.decide(host.state.proposals.single(), false)
        advanceUntilIdle()
        assertEquals(false, deputy.state.lastDecision?.accepted)
        assertEquals(listOf(null, null), host.results(id))

        deputy.session.proposeResult(GameSlot(1, 1), GameResult.WHITE_WINS)
        advanceUntilIdle()
        host.session.decide(host.state.proposals.single(), true)
        advanceUntilIdle()
        assertEquals(true, deputy.state.lastDecision?.accepted)
        assertEquals(listOf(GameResult.WHITE_WINS, null), deputy.results(id))

        host.session.setAutoAccept(host.state.guests.single { it.role == GuestRole.DEPUTY }.peer, true)
        deputy.session.proposeResult(GameSlot(1, 2), GameResult.DRAW)
        advanceUntilIdle()
        assertEquals(emptyList(), host.state.proposals)
        assertEquals(listOf(GameResult.WHITE_WINS, GameResult.DRAW), viewer.results(id))
        assertEquals(emptySet(), deputy.state.awaiting)
    }

    @Test
    fun aDeputySendsKnockoutGames() = syncTest {
        val host = Device(this, "host")
        val id = host.service.create(TournamentConfig(name = "Cup", system = PairingSystemId.KNOCKOUT))
        repeat(2) {
            host.service.execute(id, TournamentCommand.AddPlayer(Player(PlayerId("p$it"), "Player$it", "A", Gender.OTHER)))
        }
        host.service.execute(id, TournamentCommand.Start)
        host.session.host(id, "Cup")
        val deputy = Device(this, "deputy")
        join(host, deputy, GuestRole.DEPUTY)

        suspend fun final() = replay(id, deputy.log(id)).knockoutMatches.single()
        deputy.session.proposeResult(GameSlot(1, 0, final().id), GameResult.WHITE_WINS)
        advanceUntilIdle()
        host.session.decide(host.state.proposals.single(), true)
        advanceUntilIdle()
        assertEquals(GameResult.WHITE_WINS, final().games.single().result)
        assertEquals(emptySet(), deputy.state.awaiting)
    }

    @Test
    fun theHostRoleMovesToAGuest() = syncTest {
        val host = Device(this, "host")
        val id = roundRobin(host)
        host.session.host(id, "Open")
        val heir = Device(this, "heir")
        val other = Device(this, "other")
        join(host, heir, GuestRole.DEPUTY)
        join(host, other, GuestRole.VIEWER)

        host.session.handover(host.state.guests.first().peer)
        advanceUntilIdle()

        assertEquals(SyncRole.HOST, heir.state.role)
        assertEquals(LinkStatus.HOST_CHANGED, other.state.status)
        assertEquals(SyncRole.NONE, host.state.role)

        join(heir, other, GuestRole.VIEWER)
        heir.service.execute(id, TournamentCommand.RecordResult(1, 1, GameResult.DRAW))
        advanceUntilIdle()
        assertEquals(heir.log(id), other.log(id))
    }

    @Test
    fun aGuestTakesOverALostHost() = syncTest {
        val host = Device(this, "host")
        val id = roundRobin(host)
        host.session.host(id, "Open")
        val guest = Device(this, "guest")
        join(host, guest, GuestRole.VIEWER)
        val oldToken = host.state.qr!!.token
        host.session.stop()
        advanceUntilIdle()

        guest.session.takeOver()
        advanceUntilIdle()
        assertEquals(SyncRole.HOST, guest.state.role)
        assertTrue(guest.state.qr!!.token != oldToken)
    }

    @Test
    fun gamesAreTransferredToTheLibrary() = syncTest {
        val host = Device(this, "host")
        val guest = Device(this, "guest")
        val pgn = "[White \"A\"]\n[Black \"B\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n\n[White \"C\"]\n[Black \"D\"]\n\n1. d4 *\n"
        host.session.shareGames(pgn, "Games")
        guest.session.join(host.state.qr!!)
        advanceUntilIdle()

        assertEquals(LinkStatus.DONE, guest.state.status)
        assertEquals(listOf("A", "C"), guest.games.saved.value.map { it.white })
        assertEquals(GameResult.WHITE_WINS, guest.games.saved.value.first().result)
    }
}

private val noDutch = object : DutchPairingEngine {
    override suspend fun pair(trf: String): String = error("not used")
}
