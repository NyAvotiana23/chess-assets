package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.Score
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.core.tournament.Board
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.PairingEdit
import io.github.nyavotiana23.chessassets.core.tournament.Round
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.history
import io.github.nyavotiana23.chessassets.core.tournament.isPaired
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ResultPicker
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import io.github.nyavotiana23.chessassets.ui.designsystem.notation

private const val MIN_PLAYERS = 2

@Composable
fun RoundsTab(state: DetailUiState, onAction: (DetailAction) -> Unit, onClock: OpenClock) {
    val tournament = state.tournament ?: return
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val round = tournament.rounds.getOrNull(state.round - 1)
    Column(Modifier.fillMaxSize()) {
        if (round == null) {
            EmptyState(stringResource(R.string.t_no_rounds), Modifier.weight(1f))
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
                tournament.rounds.forEach {
                    FilterChip(
                        selected = it.number == state.round,
                        onClick = { onAction(DetailAction.SelectRound(it.number)) },
                        label = { Text("R${it.number}") },
                    )
                }
            }
            Pairings(state, round, onOpen = { if (state.canEnterResults) open = it }, Modifier.weight(1f))
        }
        if (!state.readOnly) RoundActions(tournament, state.busy, onAction)
    }
    val board = round?.boards?.find { it.number == open }
    if (round != null && board != null) {
        BoardSheet(state, round, board, onAction, onClock, onDismiss = { open = null })
    }
}

@Composable
private fun Pairings(ui: DetailUiState, round: Round, onOpen: (Int) -> Unit, modifier: Modifier = Modifier) {
    val state = ui.tournament ?: return
    // Points before the round (PRD F2.13).
    val points = remember(state, round.number) {
        state.history(round.number - 1).mapValues { (_, entries) -> Score(entries.sumOf { it.points.halfPoints }) }
    }

    @Composable
    fun PlayerLine(id: PlayerId, side: Side) {
        val player = state.players.getValue(id)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Icon(
                if (side == Side.WHITE) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.Circle,
                stringResource(if (side == Side.WHITE) R.string.t_white else R.string.t_black),
                Modifier.widthIn(max = 14.dp),
            )
            Text(player.titledName, Modifier.weight(1f), style = ChessAssetsType.body)
            Text(
                "${player.rating ?: "–"}  (${points[id]?.display().orEmpty()})",
                style = ChessAssetsType.bodyS,
                color = ChessAssetsTheme.colors.textMuted,
            )
        }
    }

    LazyColumn(modifier.padding(horizontal = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        items(round.boards, key = { it.number }) { board ->
            Card(
                onClick = { onOpen(board.number) },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = ChessAssetsTheme.colors.surface),
            ) {
                Row(Modifier.padding(Spacing.s), Arrangement.spacedBy(Spacing.s), Alignment.CenterVertically) {
                    Text("${board.number}", style = ChessAssetsType.titleM)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.xxs)) {
                        PlayerLine(board.white, Side.WHITE)
                        PlayerLine(board.black, Side.BLACK)
                        if (ui.awaitingHost(GameSlot(round.number, board.number))) {
                            Text(
                                stringResource(R.string.t_awaiting_host),
                                style = ChessAssetsType.label,
                                color = ChessAssetsTheme.colors.warning,
                            )
                        }
                    }
                    if (board.warnings.isNotEmpty()) {
                        Icon(Icons.Rounded.Warning, stringResource(R.string.t_edited), tint = ChessAssetsTheme.colors.warning)
                    }
                    Text(
                        board.result?.notation ?: "–",
                        Modifier.widthIn(min = Spacing.xxl),
                        style = ChessAssetsType.titleM,
                    )
                }
            }
        }
        if (round.byes.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.t_byes)) }
            items(round.byes) { bye ->
                val name = state.players[bye.player]?.titledName.orEmpty()
                Text("$name · ${stringResource(bye.kind.title)} · ${bye.points.display()}", style = ChessAssetsType.bodyS)
            }
        }
    }
}

/** The primary action of the round, disabled with a reason (DESIGN §5.3). */
@Composable
private fun RoundActions(state: TournamentState, busy: Boolean, onAction: (DetailAction) -> Unit) {
    var confirmUnpair by rememberSaveable { mutableStateOf(false) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    val swiss = state.config.system.isSwiss
    val open = state.rounds.find { !it.isComplete }
    val openBoards = open?.boards?.count { it.result == null } ?: 0
    val next = state.rounds.size + 1
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xs), Arrangement.spacedBy(Spacing.xxs)) {
        val full = Modifier.fillMaxWidth()
        fun execute(command: TournamentCommand) = onAction(DetailAction.Execute(command))
        when {
            state.status == TournamentStatus.FINISHED -> Text(stringResource(R.string.t_finished), style = ChessAssetsType.body)
            !swiss && !state.isPaired -> {
                val enough = state.players.size >= MIN_PLAYERS
                if (!enough) Text(stringResource(R.string.t_need_players, MIN_PLAYERS), style = ChessAssetsType.bodyS)
                PrimaryButton(stringResource(R.string.t_start), { execute(TournamentCommand.Start) }, full, enough && !busy)
            }
            swiss && next <= state.config.rounds -> {
                val enough = state.players.size >= MIN_PLAYERS
                if (open != null) {
                    Text(
                        pluralStringResource(R.plurals.t_reason_open, openBoards, open.number, openBoards, next),
                        style = ChessAssetsType.bodyS,
                    )
                } else if (!enough) {
                    Text(stringResource(R.string.t_need_players, MIN_PLAYERS), style = ChessAssetsType.bodyS)
                }
                PrimaryButton(
                    stringResource(R.string.t_pair_round, next),
                    { execute(TournamentCommand.PairNextRound) },
                    full,
                    open == null && enough && !busy,
                )
            }
            state.status == TournamentStatus.RUNNING -> {
                if (open != null) {
                    Text(
                        pluralStringResource(R.plurals.t_reason_finish, openBoards, open.number, openBoards),
                        style = ChessAssetsType.bodyS,
                    )
                }
                PrimaryButton(stringResource(R.string.t_finish), { confirmFinish = true }, full, open == null)
            }
        }
        val undoable = state.status == TournamentStatus.RUNNING && state.isPaired &&
            (if (swiss) state.rounds.takeLast(1) else state.rounds).none { round -> round.boards.any { it.result != null } }
        if (undoable) TextButton(stringResource(R.string.t_unpair), { confirmUnpair = true }, full)
    }
    if (confirmUnpair) {
        ConfirmDialog(
            stringResource(R.string.t_unpair),
            stringResource(R.string.t_unpair_text),
            {
                confirmUnpair = false
                onAction(DetailAction.Execute(TournamentCommand.UnpairLastRound))
            },
            { confirmUnpair = false },
        )
    }
    FinishDialog(confirmFinish, onAction) { confirmFinish = false }
}

private enum class EditStep { NONE, MENU, SWAP_FIRST, SWAP_SECOND, PAIR_WHITE, PAIR_BLACK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardSheet(
    ui: DetailUiState,
    round: Round,
    board: Board,
    onAction: (DetailAction) -> Unit,
    onClock: OpenClock,
    onDismiss: () -> Unit,
) {
    val state = ui.tournament ?: return
    var step by rememberSaveable { mutableStateOf(EditStep.NONE) }
    var first by rememberSaveable { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(Spacing.m),
            Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(stringResource(R.string.t_board, board.number), style = ChessAssetsType.titleM)
            Text("${state.players.getValue(board.white).titledName} – ${state.players.getValue(board.black).titledName}")
            ResultPicker({
                onAction(DetailAction.RecordResult(GameSlot(round.number, board.number), it))
                onDismiss()
            })
            val full = Modifier.fillMaxWidth()
            if (!ui.readOnly && board.result != null && state.status != TournamentStatus.FINISHED) {
                TextButton(stringResource(R.string.t_clear_result), {
                    onAction(DetailAction.RecordResult(GameSlot(round.number, board.number), null))
                    onDismiss()
                }, full)
            }
            if (board.result == null) {
                SecondaryButton(stringResource(R.string.t_start_clock), {
                    onDismiss()
                    // A guest's clock records nothing: results go through the host.
                    val pairing = ClockPairing(state.id.value, round.number, board.number).takeUnless { ui.readOnly }
                    onClock(state.config.timeControlJson, pairing)
                }, full)
                if (!ui.readOnly) SecondaryButton(stringResource(R.string.t_edit_pairing), { step = EditStep.MENU }, full)
            }
        }
    }

    fun edit(change: PairingEdit) {
        onAction(DetailAction.Execute(TournamentCommand.EditPairing(round.number, change)))
        onDismiss()
    }

    // Players of boards without a result, and those with a bye.
    val free = round.boards.filter { it.result == null }.flatMap { listOf(it.white, it.black) } + round.byes.map { it.player }
    val everyone = state.seeding.filter { (state.withdrawals[it] ?: Int.MAX_VALUE) > round.number }
    val close = { step = EditStep.NONE }

    @Composable
    fun choose(title: Int, options: List<PlayerId>, onPick: (PlayerId) -> Unit) =
        ChoiceDialog(stringResource(title), options, { state.players.getValue(it).titledName }, onPick, close)

    when (step) {
        EditStep.NONE -> Unit
        EditStep.MENU -> ChoiceDialog(
            stringResource(R.string.t_edit_pairing),
            listOf(R.string.t_swap_colors, R.string.t_swap_players, R.string.t_pair_manual),
            label = { stringResource(it) },
            onPick = {
                when (it) {
                    R.string.t_swap_colors -> edit(PairingEdit.SwapColours(board.number))
                    R.string.t_swap_players -> step = EditStep.SWAP_FIRST
                    else -> step = EditStep.PAIR_WHITE
                }
            },
            onDismiss = close,
        )
        EditStep.SWAP_FIRST -> choose(R.string.t_first_player, listOf(board.white, board.black)) {
            first = it.value
            step = EditStep.SWAP_SECOND
        }
        EditStep.SWAP_SECOND -> choose(R.string.t_second_player, free - PlayerId(first.orEmpty())) {
            edit(PairingEdit.SwapPlayers(PlayerId(first.orEmpty()), it))
        }
        EditStep.PAIR_WHITE -> choose(R.string.t_white, everyone) {
            first = it.value
            step = EditStep.PAIR_BLACK
        }
        EditStep.PAIR_BLACK -> choose(R.string.t_black, everyone - PlayerId(first.orEmpty())) {
            edit(PairingEdit.PairPlayers(PlayerId(first.orEmpty()), it))
        }
    }
}
