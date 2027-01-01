package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class GuestRole { VIEWER, DEPUTY }

/** The protocol of ARCHITECTURE §6.8, sent as JSON. */
@Serializable
sealed interface SyncMessage {
    /** Guest to host, always first. */
    @Serializable
    @SerialName("hello")
    data class Hello(val token: String, val appVersion: String, val deviceName: String, val lastSeq: Long = 0) : SyncMessage

    @Serializable
    @SerialName("welcome")
    data class Welcome(val role: GuestRole, val tournamentId: TournamentId? = null) : SyncMessage

    /** The full log on join, then deltas. */
    @Serializable
    @SerialName("events")
    data class Events(val fromSeq: Long, val events: List<TournamentEvent>) : SyncMessage

    /** Last applied seq. */
    @Serializable
    @SerialName("ack")
    data class Ack(val seq: Long) : SyncMessage

    /** Guest to host: the log has a gap or differs from the host's; send again what follows [afterSeq]. */
    @Serializable
    @SerialName("resync")
    data class ResyncRequest(val afterSeq: Long) : SyncMessage

    @Serializable
    @SerialName("result_proposal")
    data class ResultProposal(val game: GameSlot, val result: GameResult) : SyncMessage

    @Serializable
    @SerialName("proposal_decision")
    data class ProposalDecision(val game: GameSlot, val accepted: Boolean) : SyncMessage

    /** [promoted] makes the receiver the host; the others are told to scan the new QR code. */
    @Serializable
    @SerialName("host_handover")
    data class HostHandover(val tournamentId: TournamentId, val promoted: Boolean = true) : SyncMessage

    @Serializable
    @SerialName("game_transfer")
    data class GameTransfer(val pgn: String) : SyncMessage

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun encode(message: SyncMessage): ByteArray = json.encodeToString(serializer(), message).encodeToByteArray()

        /** @throws kotlinx.serialization.SerializationException on anything else; the input is untrusted. */
        fun decode(bytes: ByteArray): SyncMessage = json.decodeFromString(serializer(), bytes.decodeToString())
    }
}
