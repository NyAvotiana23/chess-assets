package io.github.nyavotiana23.chessassets.feature.tournament

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.clock.Period
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlMode
import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.tournament.ByeKind
import io.github.nyavotiana23.chessassets.core.tournament.DomainError
import io.github.nyavotiana23.chessassets.core.tournament.EntryKind
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.PairingWarning
import io.github.nyavotiana23.chessassets.core.tournament.TiebreakCode
import io.github.nyavotiana23.chessassets.core.tournament.TiebreakStage
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.ui.designsystem.notation
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.Json

val PairingSystemId.isSwiss: Boolean
    get() = this == PairingSystemId.SWISS_DUTCH || this == PairingSystemId.SWISS_BAKU

val PairingSystemId.isRoundRobin: Boolean
    get() = this == PairingSystemId.ROUND_ROBIN || this == PairingSystemId.DOUBLE_ROUND_ROBIN

@get:StringRes
val PairingSystemId.title: Int
    get() = when (this) {
        PairingSystemId.SWISS_DUTCH -> R.string.t_sys_swiss
        PairingSystemId.SWISS_BAKU -> R.string.t_sys_baku
        PairingSystemId.ROUND_ROBIN -> R.string.t_sys_rr
        PairingSystemId.DOUBLE_ROUND_ROBIN -> R.string.t_sys_drr
        PairingSystemId.KNOCKOUT -> R.string.t_sys_ko
    }

@get:StringRes
val PairingSystemId.info: Int
    get() = when (this) {
        PairingSystemId.SWISS_DUTCH -> R.string.t_info_swiss
        PairingSystemId.SWISS_BAKU -> R.string.t_info_baku
        PairingSystemId.ROUND_ROBIN -> R.string.t_info_rr
        PairingSystemId.DOUBLE_ROUND_ROBIN -> R.string.t_info_drr
        PairingSystemId.KNOCKOUT -> R.string.t_info_ko
    }

@get:StringRes
val TiebreakCode.title: Int
    get() = when (this) {
        TiebreakCode.DIRECT_ENCOUNTER -> R.string.t_tb_de
        TiebreakCode.BUCHHOLZ -> R.string.t_tb_bh
        TiebreakCode.BUCHHOLZ_CUT_1 -> R.string.t_tb_bh1
        TiebreakCode.BUCHHOLZ_CUT_2 -> R.string.t_tb_bh2
        TiebreakCode.MEDIAN_BUCHHOLZ -> R.string.t_tb_mbh
        TiebreakCode.SONNEBORN_BERGER -> R.string.t_tb_sb
        TiebreakCode.KOYA -> R.string.t_tb_ks
        TiebreakCode.WINS -> R.string.t_tb_win
        TiebreakCode.GAMES_WON -> R.string.t_tb_won
        TiebreakCode.GAMES_WITH_BLACK -> R.string.t_tb_bpg
        TiebreakCode.WINS_WITH_BLACK -> R.string.t_tb_bwg
        TiebreakCode.AVERAGE_OPPONENT_RATING -> R.string.t_tb_aro
        TiebreakCode.PERFORMANCE_RATING -> R.string.t_tb_tpr
        TiebreakCode.PROGRESSIVE -> R.string.t_tb_ps
    }

@get:StringRes
val TiebreakCode.info: Int
    get() = when (this) {
        TiebreakCode.DIRECT_ENCOUNTER -> R.string.t_tbi_de
        TiebreakCode.BUCHHOLZ -> R.string.t_tbi_bh
        TiebreakCode.BUCHHOLZ_CUT_1 -> R.string.t_tbi_bh1
        TiebreakCode.BUCHHOLZ_CUT_2 -> R.string.t_tbi_bh2
        TiebreakCode.MEDIAN_BUCHHOLZ -> R.string.t_tbi_mbh
        TiebreakCode.SONNEBORN_BERGER -> R.string.t_tbi_sb
        TiebreakCode.KOYA -> R.string.t_tbi_ks
        TiebreakCode.WINS -> R.string.t_tbi_win
        TiebreakCode.GAMES_WON -> R.string.t_tbi_won
        TiebreakCode.GAMES_WITH_BLACK -> R.string.t_tbi_bpg
        TiebreakCode.WINS_WITH_BLACK -> R.string.t_tbi_bwg
        TiebreakCode.AVERAGE_OPPONENT_RATING -> R.string.t_tbi_aro
        TiebreakCode.PERFORMANCE_RATING -> R.string.t_tbi_tpr
        TiebreakCode.PROGRESSIVE -> R.string.t_tbi_ps
    }

@get:StringRes
val Gender.title: Int
    get() = when (this) {
        Gender.MALE -> R.string.t_male
        Gender.FEMALE -> R.string.t_female
        Gender.OTHER -> R.string.t_other
    }

@get:StringRes
val PairingWarning.title: Int
    get() = when (this) {
        PairingWarning.ALREADY_PLAYED -> R.string.t_warn_played
        PairingWarning.THREE_SAME_COLOURS -> R.string.t_warn_three
        PairingWarning.COLOUR_DIFFERENCE -> R.string.t_warn_diff
        PairingWarning.PAIRED_TWICE -> R.string.t_warn_twice
        PairingWarning.WITHDRAWN -> R.string.t_warn_withdrawn
    }

/** What happened and what to do (DESIGN §10). */
fun Resources.errorMessage(error: DomainError): String = when (error) {
    DomainError.TournamentNotFound -> getString(R.string.t_err_not_found)
    is DomainError.NotAllowedInStatus -> getString(R.string.t_err_status)
    is DomainError.RoundIncomplete -> getString(R.string.t_err_open, error.round, error.boards.joinToString())
    is DomainError.NotEnoughPlayers -> getString(R.string.t_err_players, error.required)
    DomainError.NoMoreRounds -> getString(R.string.t_err_no_rounds)
    is DomainError.PairingFailed -> getString(R.string.t_err_pairing, error.message)
    is DomainError.UnknownPlayer, DomainError.UnknownBoard -> getString(R.string.t_err_unknown)
    is DomainError.SettingLocked -> getString(R.string.t_err_locked)
    is DomainError.ResultsAlreadyEntered -> getString(R.string.t_err_results, error.round)
    is DomainError.DuplicatePlayer -> getString(R.string.t_duplicate_title)
    is DomainError.NeedsConfirmation -> getString(R.string.t_warn_title)
    // The domain explains these in English only; the reachable ones get their own text.
    is DomainError.InvalidCommand -> getString(
        when {
            "next match" in error.reason -> R.string.t_err_next_started
            "open matches" in error.reason -> R.string.t_err_open_matches
            "finished board" in error.reason -> R.string.t_err_edit
            else -> R.string.t_err_generic
        },
    )
}

/** The time control the clock opens with, in the form `ClockRoute` expects. */
fun timeControlJson(control: TimeControl): String = Json.encodeToString(TimeControl.serializer(), control)

/** The clock of a knockout tiebreak stage (PRD F2.37). */
fun TiebreakStage.timeControl(): TimeControl = when (this) {
    is TiebreakStage.Games -> {
        val mode = if (incrementSeconds == 0) TimeControlMode.SuddenDeath else TimeControlMode.Fischer(incrementSeconds.seconds)
        TimeControl("$minutes+$incrementSeconds", listOf(Period(null, minutes.minutes, mode)))
    }
    is TiebreakStage.Armageddon -> {
        fun periods(base: Int): List<Period> = listOfNotNull(
            Period(incrementFromMove - 1, base.minutes, TimeControlMode.SuddenDeath).takeIf { incrementFromMove > 1 },
            Period(
                null,
                if (incrementFromMove > 1) Duration.ZERO else base.minutes,
                TimeControlMode.Fischer(incrementSeconds.seconds),
            ),
        )
        TimeControl("Armageddon $whiteMinutes/$blackMinutes", periods(whiteMinutes), periods(blackMinutes))
    }
}

fun Resources.stageLabel(stage: TiebreakStage): String = when (stage) {
    is TiebreakStage.Games -> getString(R.string.t_stage_games, stage.games, stage.minutes, stage.incrementSeconds)
    is TiebreakStage.Armageddon -> getString(
        R.string.t_stage_armageddon,
        stage.whiteMinutes,
        stage.blackMinutes,
        stage.incrementSeconds,
        stage.incrementFromMove,
    )
}

/** One line of the audit log (PRD F2.24). */
fun Resources.eventText(event: TournamentEvent, state: TournamentState): String {
    fun name(id: PlayerId) = state.players[id]?.fullName ?: id.value
    return when (event) {
        is TournamentEvent.TournamentCreated -> getString(R.string.t_ev_created)
        is TournamentEvent.SettingsChanged -> getString(R.string.t_ev_settings)
        is TournamentEvent.PlayerAdded -> getString(R.string.t_ev_added, event.player.fullName)
        is TournamentEvent.PlayerUpdated -> getString(R.string.t_ev_updated, event.player.fullName)
        is TournamentEvent.PlayerRemoved -> getString(R.string.t_ev_removed, name(event.id))
        is TournamentEvent.SeedingChanged -> getString(R.string.t_ev_seeding)
        is TournamentEvent.TournamentStarted -> getString(R.string.t_ev_started)
        is TournamentEvent.RoundPaired -> getString(R.string.t_ev_paired, event.round.number)
        is TournamentEvent.RoundUnpaired -> getString(R.string.t_ev_unpaired, event.round)
        is TournamentEvent.PairingEdited -> getString(R.string.t_ev_edited, event.round)
        is TournamentEvent.ResultRecorded -> getString(R.string.t_ev_result, event.round, event.board, event.result.notation)
        is TournamentEvent.ResultCorrected -> getString(
            R.string.t_ev_corrected,
            event.round,
            event.board,
            event.old.notation,
            event.new?.notation ?: getString(R.string.t_no_result),
        )
        is TournamentEvent.PlayerWithdrawn -> getString(R.string.t_ev_withdrawn, name(event.id), event.fromRound)
        is TournamentEvent.ByeRequested -> getString(R.string.t_ev_bye, name(event.id), event.round)
        is TournamentEvent.LateEntry -> getString(R.string.t_ev_late, name(event.id))
        is TournamentEvent.KnockoutGameRecorded ->
            getString(R.string.t_ev_knockout, event.matchId, event.gameIndex + 1, event.result.notation)
        is TournamentEvent.TournamentFinished -> getString(R.string.t_ev_finished)
    }
}

@get:StringRes
val ByeKind.title: Int
    get() = when (this) {
        ByeKind.PAIRING_ALLOCATED -> R.string.t_bye_pab
        ByeKind.REQUESTED -> R.string.t_bye_requested
        ByeKind.LATE_ENTRY -> R.string.t_bye_late
    }

@get:StringRes
val EntryKind.title: Int
    get() = when (this) {
        EntryKind.GAME -> R.string.t_entry_game
        EntryKind.FORFEIT_WIN -> R.string.t_entry_fwin
        EntryKind.FORFEIT_LOSS -> R.string.t_entry_floss
        EntryKind.PAIRING_BYE -> R.string.t_entry_bye
        EntryKind.REQUESTED_BYE -> R.string.t_entry_req
        EntryKind.ABSENT -> R.string.t_entry_absent
        EntryKind.PENDING -> R.string.t_entry_pending
    }
