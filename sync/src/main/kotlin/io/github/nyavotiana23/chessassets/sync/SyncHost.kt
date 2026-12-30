package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.tournament.CommandResult
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

const val MAX_GUESTS = 8
private const val HELLO_TIMEOUT_MS = 10_000L
private const val HANDOVER_TIMEOUT_MS = 5_000L

/** One running side of a session. */
internal sealed interface SyncEndpoint {
    val state: StateFlow<SyncState>

    suspend fun run()
}

/**
 * The single source of truth of a shared tournament (PRD F3.1), or the sender of [gamesPgn] when
 * [qr] carries no tournament. Every input is handled under [lock].
 */
internal class SyncHost(
    private val transport: SyncTransport,
    private val tournaments: TournamentRepository,
    private val service: TournamentService,
    private val games: GameRepository,
    private val qr: QrPayload,
    sessionName: String,
    private val gamesPgn: String? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : SyncEndpoint {
    private class Peer {
        /** null until a valid Hello. */
        var name: String? = null
        var role: GuestRole? = null
        var lastSeq = 0L
        var sent = 0L
    }

    private val id = qr.tournamentId
    private val lock = Mutex()
    private val peers = linkedMapOf<PeerId, Peer>()

    // By device name, so that a guest keeps its rights when it reconnects.
    private val roles = mutableMapOf<String, GuestRole>()
    private val autoAccept = mutableSetOf<String>()
    private val rejected = mutableSetOf<String>()
    private val proposals = mutableListOf<Proposal>()
    private var leaving: Pair<PeerId, CompletableDeferred<Unit>>? = null

    private val mutableState = MutableStateFlow(
        SyncState(SyncRole.HOST, LinkStatus.HOSTING, id, sessionName, qr),
    )
    override val state = mutableState.asStateFlow()

    override suspend fun run(): Unit = coroutineScope {
        if (id != null) launch { tournaments.observe(id).collect { lock.withLock { broadcast() } } }
        transport.advertise(SessionInfo(qr.endpointName, qr.token, id)).collect { event ->
            lock.withLock {
                handle(event)
                publish()
            }
        }
    }

    private suspend fun CoroutineScope.handle(event: TransportEvent) {
        when (event) {
            is TransportEvent.Connected -> {
                if (peers.size >= MAX_GUESTS) {
                    transport.disconnect(event.peer)
                    return
                }
                val peer = Peer()
                peers[event.peer] = peer
                launch {
                    delay(HELLO_TIMEOUT_MS)
                    lock.withLock { if (peers[event.peer] === peer && peer.name == null) drop(event.peer) }
                }
            }
            is TransportEvent.Received -> receive(event.peer, event.message)
            is TransportEvent.Disconnected -> {
                peers.remove(event.peer)
                if (leaving?.first == event.peer) leaving?.second?.complete(Unit)
            }
            is TransportEvent.Failed -> mutableState.update { it.copy(status = LinkStatus.FAILED, error = event.reason) }
        }
    }

    private suspend fun receive(from: PeerId, bytes: ByteArray) {
        val peer = peers[from] ?: return
        val message = runCatching { SyncMessage.decode(bytes) }.getOrNull() ?: return drop(from)
        val name = peer.name ?: return hello(from, peer, message)
        when (message) {
            is SyncMessage.ResyncRequest -> if (peer.role != null) sendEvents(from, peer, message.afterSeq)
            is SyncMessage.ResultProposal -> if (peer.role == GuestRole.DEPUTY && id != null) {
                val proposal = Proposal(name, message.round, message.board, message.result)
                proposals.removeAll { it.from == name && it.round == message.round && it.board == message.board }
                if (name in autoAccept) apply(proposal, true) else proposals += proposal
            }
            is SyncMessage.GameTransfer -> if (peer.role != null) games.importReceived(message.pgn, clock())
            else -> Unit
        }
    }

    /** The first message must be a Hello with the token of the QR code (PRD F3.9). */
    private suspend fun hello(from: PeerId, peer: Peer, message: SyncMessage) {
        if (message !is SyncMessage.Hello || !MessageDigest.isEqual(message.token.toByteArray(), qr.token.toByteArray()) ||
            message.deviceName in rejected
        ) {
            return drop(from)
        }
        // A reconnection may arrive before the old link is reported lost.
        peers.filter { it.value.name == message.deviceName }.keys.toList().forEach { drop(it) }
        peer.name = message.deviceName
        peer.lastSeq = message.lastSeq
        if (gamesPgn != null) {
            peer.role = GuestRole.VIEWER
            send(from, SyncMessage.Welcome(GuestRole.VIEWER))
            send(from, SyncMessage.GameTransfer(gamesPgn))
        } else {
            roles[message.deviceName]?.let { admit(from, peer, it) }
        }
    }

    private suspend fun admit(to: PeerId, peer: Peer, role: GuestRole) {
        val wasAdmitted = peer.role != null
        peer.role = role
        roles[peer.name!!] = role
        send(to, SyncMessage.Welcome(role, id))
        if (wasAdmitted || id == null) return
        // One event of overlap lets the guest see that its copy is from the same history.
        val last = tournaments.events(id).lastOrNull()?.seq ?: 0
        sendEvents(to, peer, if (peer.lastSeq in 1..last) peer.lastSeq - 1 else 0)
    }

    private suspend fun sendEvents(to: PeerId, peer: Peer, after: Long) {
        val tournament = id ?: return
        val events = tournaments.events(tournament, after)
        peer.sent = events.lastOrNull()?.seq ?: after
        send(to, SyncMessage.Events(after, events))
    }

    private suspend fun broadcast() {
        val tournament = id ?: return
        for ((to, peer) in peers) {
            if (peer.role != null && tournaments.events(tournament, peer.sent).isNotEmpty()) sendEvents(to, peer, peer.sent)
        }
    }

    private suspend fun apply(proposal: Proposal, accept: Boolean) {
        val tournament = id ?: return
        val command = TournamentCommand.RecordResult(proposal.round, proposal.board, proposal.result)
        val accepted = accept && service.execute(tournament, command) is CommandResult.Success
        val decision = SyncMessage.ProposalDecision(proposal.round, proposal.board, accepted)
        peers.filter { it.value.name == proposal.from }.keys.forEach { send(it, decision) }
    }

    suspend fun accept(peer: PeerId, role: GuestRole) = locked {
        val guest = peers[peer]?.takeIf { it.name != null } ?: return@locked
        if (role == GuestRole.VIEWER) {
            autoAccept -= guest.name!!
            proposals.removeAll { it.from == guest.name }
        }
        admit(peer, guest, role)
    }

    suspend fun reject(peer: PeerId) = locked {
        peers[peer]?.name?.let {
            rejected += it
            roles -= it
            autoAccept -= it
        }
        drop(peer)
    }

    suspend fun setAutoAccept(peer: PeerId, on: Boolean) = locked {
        val name = peers[peer]?.takeIf { it.role == GuestRole.DEPUTY }?.name ?: return@locked
        if (!on) {
            autoAccept -= name
            return@locked
        }
        autoAccept += name
        val waiting = proposals.filter { it.from == name }
        proposals.removeAll(waiting)
        waiting.forEach { apply(it, true) }
    }

    suspend fun decide(proposal: Proposal, accept: Boolean) = locked {
        if (proposals.remove(proposal)) apply(proposal, accept)
    }

    /** Sends the whole log again. */
    suspend fun resend(peer: PeerId) = locked {
        peers[peer]?.takeIf { it.role != null }?.let { sendEvents(peer, it, 0) }
    }

    /** Makes [peer] the host (PRD F3.7). True once the message had time to arrive, so this side can stop. */
    suspend fun handover(peer: PeerId): Boolean {
        val tournament = id ?: return false
        val gone = CompletableDeferred<Unit>()
        lock.withLock {
            if (peers[peer]?.role == null) return false
            broadcast()
            leaving = peer to gone
            for ((to, guest) in peers) {
                if (guest.role != null) send(to, SyncMessage.HostHandover(tournament, promoted = to == peer))
            }
        }
        // The promoted guest drops the link as soon as it has the message.
        withTimeoutOrNull(HANDOVER_TIMEOUT_MS) { gone.await() }
        return true
    }

    private suspend fun locked(block: suspend () -> Unit) = lock.withLock {
        block()
        publish()
    }

    private fun publish() {
        val guests = peers.mapNotNull { (id, peer) -> peer.name?.let { Guest(id, it, peer.role, it in autoAccept) } }
        mutableState.update { it.copy(guests = guests, proposals = proposals.toList()) }
    }

    private suspend fun drop(peer: PeerId) {
        peers.remove(peer)
        transport.disconnect(peer)
    }

    private suspend fun send(to: PeerId, message: SyncMessage) {
        try {
            transport.send(to, SyncMessage.encode(message))
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception) {
            // The link is gone; a Disconnected event follows and the guest resynchronises.
        }
    }
}
