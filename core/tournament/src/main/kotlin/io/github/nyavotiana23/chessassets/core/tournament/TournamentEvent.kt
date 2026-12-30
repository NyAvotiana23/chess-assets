package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The append-only log a tournament is the fold of (ARCHITECTURE §6.4).
 * [seq] starts at 1 and increases by one; [at] is epoch milliseconds.
 */
@Serializable
sealed interface TournamentEvent {
    val seq: Long
    val at: Long

    @Serializable
    @SerialName("created")
    data class TournamentCreated(override val seq: Long, override val at: Long, val config: TournamentConfig) : TournamentEvent

    @Serializable
    @SerialName("settings_changed")
    data class SettingsChanged(override val seq: Long, override val at: Long, val config: TournamentConfig) : TournamentEvent

    @Serializable
    @SerialName("player_added")
    data class PlayerAdded(override val seq: Long, override val at: Long, val player: Player) : TournamentEvent

    @Serializable
    @SerialName("player_updated")
    data class PlayerUpdated(override val seq: Long, override val at: Long, val player: Player) : TournamentEvent

    @Serializable
    @SerialName("player_removed")
    data class PlayerRemoved(override val seq: Long, override val at: Long, val id: PlayerId) : TournamentEvent

    @Serializable
    @SerialName("seeding_changed")
    data class SeedingChanged(override val seq: Long, override val at: Long, val order: List<PlayerId>) : TournamentEvent

    /** [initialColor] is the resolved colour of the top seed; [knockoutMatches] is the whole bracket. */
    @Serializable
    @SerialName("started")
    data class TournamentStarted(
        override val seq: Long,
        override val at: Long,
        val initialColor: Side = Side.WHITE,
        val knockoutMatches: List<KnockoutMatch> = emptyList(),
    ) : TournamentEvent

    @Serializable
    @SerialName("round_paired")
    data class RoundPaired(override val seq: Long, override val at: Long, val round: Round) : TournamentEvent

    @Serializable
    @SerialName("round_unpaired")
    data class RoundUnpaired(override val seq: Long, override val at: Long, val round: Int) : TournamentEvent

    @Serializable
    @SerialName("pairing_edited")
    data class PairingEdited(
        override val seq: Long,
        override val at: Long,
        val round: Int,
        val edit: PairingEdit,
        val warnings: List<PairingWarning> = emptyList(),
    ) : TournamentEvent

    @Serializable
    @SerialName("result_recorded")
    data class ResultRecorded(override val seq: Long, override val at: Long, val round: Int, val board: Int, val result: GameResult) :
        TournamentEvent

    /** [new] null clears the result. */
    @Serializable
    @SerialName("result_corrected")
    data class ResultCorrected(
        override val seq: Long,
        override val at: Long,
        val round: Int,
        val board: Int,
        val old: GameResult,
        val new: GameResult?,
    ) : TournamentEvent

    @Serializable
    @SerialName("player_withdrawn")
    data class PlayerWithdrawn(override val seq: Long, override val at: Long, val id: PlayerId, val fromRound: Int) : TournamentEvent

    @Serializable
    @SerialName("bye_requested")
    data class ByeRequested(override val seq: Long, override val at: Long, val id: PlayerId, val round: Int) : TournamentEvent

    /** Follows the [PlayerAdded] of a player who joins after round 1; [missedRoundPoints] is per missed round. */
    @Serializable
    @SerialName("late_entry")
    data class LateEntry(override val seq: Long, override val at: Long, val id: PlayerId, val missedRoundPoints: Score) : TournamentEvent

    @Serializable
    @SerialName("knockout_game")
    data class KnockoutGameRecorded(
        override val seq: Long,
        override val at: Long,
        val matchId: String,
        val gameIndex: Int,
        val result: GameResult,
    ) : TournamentEvent

    @Serializable
    @SerialName("finished")
    data class TournamentFinished(override val seq: Long, override val at: Long) : TournamentEvent
}
