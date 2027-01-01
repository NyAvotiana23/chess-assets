package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import kotlinx.serialization.Serializable

/** What the user asks for. [TournamentService] validates it and turns it into events. */
sealed interface TournamentCommand {
    data class ChangeSettings(val config: TournamentConfig) : TournamentCommand

    /** [allowDuplicate] confirms a same-name player (PRD F2.7). */
    data class AddPlayer(val player: Player, val allowDuplicate: Boolean = false) : TournamentCommand

    data class UpdatePlayer(val player: Player) : TournamentCommand

    data class RemovePlayer(val id: PlayerId) : TournamentCommand

    data class ReorderSeeding(val order: List<PlayerId>) : TournamentCommand

    data object Start : TournamentCommand

    data object PairNextRound : TournamentCommand

    data object UnpairLastRound : TournamentCommand

    /** [confirmed] applies the edit even when it breaks a rule (PRD F2.22). */
    data class EditPairing(val round: Int, val edit: PairingEdit, val confirmed: Boolean = false) : TournamentCommand

    /** Records or corrects a result; null clears it. */
    data class RecordResult(val round: Int, val board: Int, val result: GameResult?) : TournamentCommand

    data class Withdraw(val id: PlayerId, val fromRound: Int) : TournamentCommand

    data class RequestBye(val id: PlayerId, val round: Int) : TournamentCommand

    data class AddLateEntry(val player: Player, val missedRoundPoints: Score = Score.ZERO, val allowDuplicate: Boolean = false) :
        TournamentCommand

    data class RecordKnockoutGame(val matchId: String, val gameIndex: Int, val result: GameResult) : TournamentCommand

    data object Finish : TournamentCommand
}

/** Typed failures; the UI turns them into messages that say what to do. */
sealed interface DomainError {
    data object TournamentNotFound : DomainError

    data class NotAllowedInStatus(val status: TournamentStatus) : DomainError

    data class RoundIncomplete(val round: Int, val boards: List<Int>) : DomainError

    data class NotEnoughPlayers(val required: Int) : DomainError

    data object NoMoreRounds : DomainError

    data class PairingFailed(val message: String) : DomainError

    data class UnknownPlayer(val id: PlayerId) : DomainError

    data object UnknownBoard : DomainError

    /** Retry with `allowDuplicate` after confirmation. */
    data class DuplicatePlayer(val existing: PlayerId) : DomainError

    /** The setting cannot change once round 1 is paired (PRD F2.1). */
    data class SettingLocked(val setting: String) : DomainError

    /** A round with results cannot be unpaired. */
    data class ResultsAlreadyEntered(val round: Int) : DomainError

    /** Retry with `confirmed` after confirmation. */
    data class NeedsConfirmation(val warnings: List<PairingWarning>) : DomainError

    data class InvalidCommand(val reason: String) : DomainError
}

sealed interface CommandResult {
    /** [suggestWithdrawal]: players who just lost by forfeit; ask to withdraw them (PRD F2.21). */
    data class Success(val state: TournamentState, val suggestWithdrawal: List<PlayerId> = emptyList()) : CommandResult

    data class Failure(val error: DomainError) : CommandResult
}

/** Where a result belongs: the [board] of a [round], or in a knockout the game of index [board] in the match [matchId]. */
@Serializable
data class GameSlot(val round: Int, val board: Int, val matchId: String? = null) {
    fun record(result: GameResult): TournamentCommand = if (matchId == null) {
        TournamentCommand.RecordResult(round, board, result)
    } else {
        TournamentCommand.RecordKnockoutGame(matchId, board, result)
    }
}
