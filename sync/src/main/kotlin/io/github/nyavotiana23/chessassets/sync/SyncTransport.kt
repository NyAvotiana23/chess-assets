package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.model.TournamentId
import kotlinx.coroutines.flow.Flow

@JvmInline
value class PeerId(val value: String)

/** What a host advertises. [tournamentId] is null when only games are shared. */
data class SessionInfo(val endpointName: String, val token: String, val tournamentId: TournamentId? = null)

sealed interface TransportEvent {
    data class Connected(val peer: PeerId, val name: String) : TransportEvent

    class Received(val peer: PeerId, val message: ByteArray) : TransportEvent

    data class Disconnected(val peer: PeerId) : TransportEvent

    data class Failed(val reason: String) : TransportEvent

    companion object {
        /** [Failed.reason] on a phone without Google Play services; other reasons are system messages. */
        const val NO_PLAY_SERVICES = "no_play_services"
    }
}

/** The radio link (ARCHITECTURE §6.8). Cancelling a flow stops advertising or discovery and disconnects. */
interface SyncTransport {
    fun advertise(session: SessionInfo): Flow<TransportEvent>

    fun connect(qr: QrPayload): Flow<TransportEvent>

    suspend fun send(peer: PeerId, message: ByteArray)

    suspend fun disconnect(peer: PeerId)
}
