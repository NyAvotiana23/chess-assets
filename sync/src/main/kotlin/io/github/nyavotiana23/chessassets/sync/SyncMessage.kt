package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.TournamentId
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
    data class Hello(val token: String, val appVersion: String, val deviceName: String) : SyncMessage

    @Serializable
    @SerialName("welcome")
    data class Welcome(val role: GuestRole, val tournamentId: TournamentId? = null) : SyncMessage

    /** The full log on join, then deltas. */
    @Serializable
    @SerialName("events")
    data class Events(val fromSeq: Long, val events: List<TournamentEvent>) : SyncMessage

    /** Last applied seq; resync starts after it. */
    @Serializable
    @SerialName("ack")
    data class Ack(val seq: Long) : SyncMessage

    @Serializable
    @SerialName("result_proposal")
    data class ResultProposal(val round: Int, val board: Int, val result: GameResult) : SyncMessage

    @Serializable
    @SerialName("proposal_decision")
    data class ProposalDecision(val round: Int, val board: Int, val accepted: Boolean) : SyncMessage

    /** Sent to the guest that becomes host; the others reconnect to the new QR code. */
    @Serializable
    @SerialName("host_handover")
    data class HostHandover(val tournamentId: TournamentId) : SyncMessage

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
