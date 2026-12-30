package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.isPaired
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.DestructiveButton
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** [onEdit] with null opens the form for a new player. */
@Composable
fun PlayersTab(state: TournamentState, readOnly: Boolean, onAction: (DetailAction) -> Unit, onEdit: (PlayerId?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { onAction(DetailAction.ImportPlayers(context.readText(uri).orEmpty())) }
    }
    val paired = state.isPaired
    // Round robin and knockout schedules cannot take a new player once built.
    val canAdd = !readOnly && state.status != TournamentStatus.FINISHED && (!paired || state.config.system.isSwiss)

    Column(Modifier.fillMaxSize()) {
        if (state.players.isEmpty()) {
            EmptyState(stringResource(R.string.t_no_players), Modifier.weight(1f))
        } else {
            PlayerList(state, readOnly, onAction, onOpen = { menu = it.value }, Modifier.weight(1f))
        }
        if (canAdd) {
            Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs), Arrangement.spacedBy(Spacing.xs)) {
                SecondaryButton(
                    stringResource(R.string.t_import_players),
                    { picker.launch(arrayOf("*/*")) },
                    Modifier.fillMaxWidth(),
                )
                PrimaryButton(
                    stringResource(if (paired) R.string.t_late_entry else R.string.t_add_player),
                    { onEdit(null) },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
    menu?.let { id ->
        if (PlayerId(id) in state.players) {
            if (readOnly) {
                PlayerCardSheet(StandingsCalculator().playerCard(state, PlayerId(id))) { menu = null }
            } else {
                PlayerActions(state, PlayerId(id), onAction, onEdit, onDismiss = { menu = null })
            }
        }
    }
}

@Composable
private fun PlayerList(
    state: TournamentState,
    readOnly: Boolean,
    onAction: (DetailAction) -> Unit,
    onOpen: (PlayerId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reorderable = !state.isPaired && !readOnly
    // A local copy follows the finger; the stored order replaces it once saved.
    var order by remember(state.seeding) { mutableStateOf(state.seeding) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        order = order.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }

    fun save(new: List<PlayerId>) {
        if (new != state.seeding) onAction(DetailAction.Execute(TournamentCommand.ReorderSeeding(new)))
    }

    fun move(from: Int, to: Int) = save(order.toMutableList().apply { add(to, removeAt(from)) })

    LazyColumn(modifier, listState) {
        itemsIndexed(order, key = { _, id -> id.value }) { index, id ->
            val player = state.players[id] ?: return@itemsIndexed
            ReorderableItem(reorder, key = id.value) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(id) }.heightIn(min = Sizes.touchTarget).padding(start = Spacing.m),
                        Arrangement.spacedBy(Spacing.s),
                        Alignment.CenterVertically,
                    ) {
                        Text("${index + 1}", Modifier.widthIn(min = Spacing.xl), style = ChessAssetsType.body)
                        Column(Modifier.weight(1f).padding(vertical = Spacing.xs)) {
                            Text(player.titledName, style = ChessAssetsType.body)
                            val withdrawn = state.withdrawals[id]?.let { stringResource(R.string.t_withdrawn_from, it) }
                            val byes = state.requestedByes.filterValues { id in it }.keys.sorted()
                            val bye = byes.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.t_bye_in, it.joinToString()) }
                            val details = listOfNotNull(player.club, withdrawn, bye).joinToString(" · ")
                            if (details.isNotEmpty()) {
                                Text(details, style = ChessAssetsType.bodyS, color = ChessAssetsTheme.colors.textMuted)
                            }
                        }
                        Text(player.rating?.toString() ?: stringResource(R.string.t_unrated), style = ChessAssetsType.body)
                        if (reorderable) {
                            IconButton({}, Modifier.draggableHandle(onDragStopped = { save(order) })) {
                                Icon(Icons.Rounded.DragHandle, stringResource(R.string.t_drag))
                            }
                        }
                    }
                    if (reorderable) {
                        // Buttons for those who cannot drag.
                        Row(Modifier.fillMaxWidth(), Arrangement.End) {
                            IconButton({ move(index, index - 1) }, enabled = index > 0) {
                                Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.t_move_up))
                            }
                            IconButton({ move(index, index + 1) }, enabled = index < order.lastIndex) {
                                Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.t_move_down))
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

private enum class PlayerDialog { NONE, WITHDRAW, BYE, DELETE, CARD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerActions(
    state: TournamentState,
    id: PlayerId,
    onAction: (DetailAction) -> Unit,
    onEdit: (PlayerId) -> Unit,
    onDismiss: () -> Unit,
) {
    val player = state.players.getValue(id)
    var dialog by rememberSaveable { mutableStateOf(PlayerDialog.NONE) }
    val running = state.status == TournamentStatus.RUNNING
    val futureRounds = ((state.rounds.size + 1)..state.config.rounds).toList()
    // Round robin rounds exist in advance, so a player can leave from the first one still open.
    val leaveFrom = if (state.config.system.isSwiss) {
        state.rounds.size + 1
    } else {
        state.rounds.find { !it.isComplete }?.number ?: (state.rounds.size + 1)
    }
    val leaveRounds = (leaveFrom.coerceAtLeast(1)..state.config.rounds).toList()

    fun execute(command: TournamentCommand) {
        onAction(DetailAction.Execute(command))
        onDismiss()
    }

    ModalBottomSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
            Text(player.titledName, style = ChessAssetsType.titleM)
            val full = Modifier.fillMaxWidth()
            SecondaryButton(stringResource(R.string.t_edit_player), {
                onEdit(id)
                onDismiss()
            }, full)
            SecondaryButton(stringResource(R.string.t_player_card), { dialog = PlayerDialog.CARD }, full)
            if (state.config.system.isSwiss && state.status != TournamentStatus.FINISHED && futureRounds.isNotEmpty()) {
                SecondaryButton(stringResource(R.string.t_request_bye), { dialog = PlayerDialog.BYE }, full)
            }
            if (!state.isPaired) {
                DestructiveButton(stringResource(R.string.action_delete), { dialog = PlayerDialog.DELETE }, full)
            } else if (running && id !in state.withdrawals && leaveRounds.isNotEmpty()) {
                DestructiveButton(stringResource(R.string.t_withdraw), { dialog = PlayerDialog.WITHDRAW }, full)
            }
        }
    }
    val close = { dialog = PlayerDialog.NONE }
    when (dialog) {
        PlayerDialog.NONE -> Unit
        PlayerDialog.DELETE -> ConfirmDialog(
            stringResource(R.string.action_delete),
            stringResource(R.string.t_delete_player, player.fullName),
            { execute(TournamentCommand.RemovePlayer(id)) },
            close,
            confirmLabel = stringResource(R.string.action_delete),
        )
        PlayerDialog.WITHDRAW -> ChoiceDialog(
            stringResource(R.string.t_withdraw_from),
            leaveRounds,
            label = { stringResource(R.string.t_bye_round, it) },
            onPick = { execute(TournamentCommand.Withdraw(id, it)) },
            onDismiss = close,
        )
        PlayerDialog.BYE -> ChoiceDialog(
            stringResource(R.string.t_request_bye),
            futureRounds,
            label = { stringResource(R.string.t_bye_round, it) },
            onPick = { execute(TournamentCommand.RequestBye(id, it)) },
            onDismiss = close,
        )
        PlayerDialog.CARD -> PlayerCardSheet(StandingsCalculator().playerCard(state, id), close)
    }
}
