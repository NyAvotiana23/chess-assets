package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot

enum class SyncRole { NONE, HOST, GUEST }

enum class LinkStatus {
    IDLE,
    HOSTING,
    SEARCHING,
    WAITING_APPROVAL,
    CONNECTED,
    RECONNECTING,

    /** The host role moved to another phone; scan its code. */
    HOST_CHANGED,
    REJECTED,

    /** The games have arrived. */
    DONE,
    FAILED,
}

/** A guest as the host sees it. [role] is null until the host accepts. */
data class Guest(val peer: PeerId, val name: String, val role: GuestRole?, val autoAccept: Boolean = false)

/** A result sent by a deputy, waiting for the host. */
data class Proposal(val from: String, val game: GameSlot, val result: GameResult)

data class SyncState(
    val role: SyncRole = SyncRole.NONE,
    val status: LinkStatus = LinkStatus.IDLE,
    val tournamentId: TournamentId? = null,
    val sessionName: String = "",
    /** Host: the code to show. */
    val qr: QrPayload? = null,
    val guests: List<Guest> = emptyList(),
    val proposals: List<Proposal> = emptyList(),
    /** Guest: the role the host granted. */
    val guestRole: GuestRole? = null,
    /** Guest: the local copy has received the host's log. */
    val synced: Boolean = false,
    /** Deputy: games whose result was sent and is not yet decided. */
    val awaiting: Set<GameSlot> = emptySet(),
    val lastDecision: SyncMessage.ProposalDecision? = null,
    val gamesReceived: Int = 0,
    /** Why [status] is FAILED, see [TransportEvent.Failed]. */
    val error: String? = null,
) {
    val isDeputy: Boolean get() = role == SyncRole.GUEST && guestRole == GuestRole.DEPUTY
}
