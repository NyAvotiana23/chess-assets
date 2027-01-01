package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.replay
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update

private const val MAX_REFUSALS = 3

/** Follows a host, keeping a full copy of the tournament in its own database (ARCHITECTURE §6.8). */
internal class SyncGuest(
    private val transport: SyncTransport,
    private val tournaments: TournamentRepository,
    private val games: GameRepository,
    private val qr: QrPayload,
    private val deviceName: String,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Called once the link is closed when the host handed its role to this phone. */
    private val onPromoted: (TournamentId) -> Unit = {},
) : SyncEndpoint {
    private val mutableState = MutableStateFlow(
        SyncState(SyncRole.GUEST, LinkStatus.SEARCHING, qr.tournamentId, qr.endpointName),
    )
    override val state = mutableState.asStateFlow()

    private var host: PeerId? = null
    private var welcomed = false
    private var refusals = 0
    private var finished = false
    private var promotedTo: TournamentId? = null

    override suspend fun run() {
        transport.connect(qr).takeWhile {
            handle(it)
            !finished
        }.collect()
        promotedTo?.let(onPromoted)
    }

    private suspend fun handle(event: TransportEvent) {
        when (event) {
            is TransportEvent.Connected -> {
                host = event.peer
                welcomed = false
                val last = state.value.tournamentId?.let { tournaments.events(it).lastOrNull()?.seq } ?: 0
                send(SyncMessage.Hello(qr.token, "1", deviceName, last))
                status(LinkStatus.WAITING_APPROVAL)
            }
            is TransportEvent.Received -> runCatching { SyncMessage.decode(event.message) }.getOrNull()?.let { receive(it) }
            is TransportEvent.Disconnected -> {
                host = null
                // Closed again and again before any welcome: the code is stale or the host refused.
                if (!welcomed && ++refusals >= MAX_REFUSALS) finish(LinkStatus.REJECTED) else status(LinkStatus.RECONNECTING)
                mutableState.update { it.copy(awaiting = emptySet()) }
            }
            is TransportEvent.Failed -> {
                mutableState.update { it.copy(error = event.reason) }
                finish(LinkStatus.FAILED)
            }
        }
    }

    private suspend fun receive(message: SyncMessage) {
        when (message) {
            is SyncMessage.Welcome -> {
                welcomed = true
                refusals = 0
                mutableState.update {
                    it.copy(
                        status = LinkStatus.CONNECTED,
                        guestRole = message.role,
                        tournamentId = message.tournamentId ?: it.tournamentId,
                    )
                }
            }
            is SyncMessage.Events -> if (welcomed) store(message)
            is SyncMessage.ProposalDecision -> mutableState.update {
                it.copy(awaiting = it.awaiting - message.game, lastDecision = message)
            }
            is SyncMessage.HostHandover -> {
                if (message.promoted) promotedTo = message.tournamentId
                finish(LinkStatus.HOST_CHANGED)
            }
            is SyncMessage.GameTransfer -> if (welcomed) {
                val count = games.importReceived(message.pgn, clock())
                mutableState.update { it.copy(gamesReceived = count) }
                finish(LinkStatus.DONE)
            }
            else -> Unit
        }
    }

    /** Idempotent on seq; asks again after a gap; the host's history wins over a different local one. */
    private suspend fun store(message: SyncMessage.Events) {
        val id = state.value.tournamentId ?: return
        try {
            val local = tournaments.events(id)
            val last = local.lastOrNull()?.seq ?: 0
            if (message.fromSeq > last) return send(SyncMessage.ResyncRequest(last))
            val received = message.events.lastOrNull()?.seq ?: message.fromSeq
            val differs = message.events.any { it.seq in 1..last && local[(it.seq - 1).toInt()] != it } ||
                (message.fromSeq == 0L && received < last)
            if (differs) {
                if (message.fromSeq != 0L) return send(SyncMessage.ResyncRequest(0))
                replace(id, message.events)
            } else {
                tournaments.append(id, message.events.filter { it.seq > last })
            }
            val newLast = tournaments.events(id).lastOrNull()?.seq ?: 0
            mutableState.update { it.copy(synced = newLast > 0) }
            send(SyncMessage.Ack(newLast))
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // A log that does not replay comes from an incompatible or hostile host.
            mutableState.update { it.copy(error = e.message) }
            finish(LinkStatus.FAILED)
        }
    }

    private suspend fun replace(id: TournamentId, events: List<TournamentEvent>) {
        // Everything is checked before the local copy is touched.
        require(events.firstOrNull() is TournamentEvent.TournamentCreated) { "Incomplete log" }
        require(events.withIndex().all { (index, event) -> event.seq == index + 1L }) { "Broken log" }
        replay(id, events)
        tournaments.delete(id)
        tournaments.append(id, events)
    }

    /** Deputies only; false when there is no link to the host. */
    suspend fun propose(game: GameSlot, result: GameResult): Boolean {
        if (!state.value.isDeputy || host == null) return false
        mutableState.update { it.copy(awaiting = it.awaiting + game, lastDecision = null) }
        send(SyncMessage.ResultProposal(game, result))
        return true
    }

    private fun status(status: LinkStatus) = mutableState.update { it.copy(status = status) }

    private fun finish(status: LinkStatus) {
        finished = true
        status(status)
    }

    private suspend fun send(message: SyncMessage) {
        val to = host ?: return
        try {
            transport.send(to, SyncMessage.encode(message))
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception) {
            // A Disconnected event follows; the next connection resynchronises.
        }
    }
}
