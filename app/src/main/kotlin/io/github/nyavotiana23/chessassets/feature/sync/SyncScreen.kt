package io.github.nyavotiana23.chessassets.feature.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.sync.LinkStatus
import io.github.nyavotiana23.chessassets.sync.QrPayload
import io.github.nyavotiana23.chessassets.sync.SyncRole
import io.github.nyavotiana23.chessassets.sync.SyncState
import io.github.nyavotiana23.chessassets.sync.TransportEvent
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

private enum class Choice { NONE, JOIN, GAMES }

@Composable
fun SyncScreen(onBack: () -> Unit, onOpenTournament: (String) -> Unit, viewModel: SyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var choice by rememberSaveable { mutableStateOf(Choice.NONE) }
    val title = when {
        state.role == SyncRole.HOST -> R.string.sync_share_title
        state.role == SyncRole.GUEST || choice == Choice.JOIN -> R.string.sync_join_title
        viewModel.sharing -> R.string.sync_share_title
        choice == Choice.GAMES -> R.string.sync_send_games
        else -> R.string.sync_title
    }
    val gamesName = stringResource(R.string.sync_games_session)
    ScreenScaffold(stringResource(title), onBack) {
        val leave = {
            viewModel.session.stop()
            choice = Choice.NONE
        }
        when {
            state.role == SyncRole.HOST -> HostContent(state, viewModel, leave)
            state.role == SyncRole.GUEST -> GuestContent(
                state = state,
                opened = viewModel.opened,
                onOpen = {
                    viewModel.opened = true
                    onOpenTournament(it)
                },
                onTakeOver = viewModel.session::takeOver,
                onScanAgain = {
                    viewModel.opened = false
                    leave()
                    choice = Choice.JOIN
                },
                onLeave = leave,
            )
            viewModel.sharing -> PermissionGate(camera = false) {
                LaunchedEffect(Unit) {
                    if (!viewModel.autoShared) {
                        viewModel.autoShared = true
                        viewModel.share(gamesName)
                    }
                }
                EmptyState(
                    stringResource(R.string.sync_not_sharing),
                    actionLabel = stringResource(R.string.sync_share_action),
                    onAction = { viewModel.share(gamesName) },
                )
            }
            choice == Choice.JOIN -> PermissionGate(camera = true) {
                JoinContent { qr ->
                    viewModel.opened = false
                    viewModel.session.join(qr)
                }
            }
            choice == Choice.GAMES -> {
                val games by viewModel.library.collectAsStateWithLifecycle()
                GamesContent(games) { pgn, name -> viewModel.session.shareGames(pgn, name) }
            }
            else -> Column(Modifier.fillMaxWidth().padding(Spacing.m), Arrangement.spacedBy(Spacing.m)) {
                Text(stringResource(R.string.sync_intro), style = ChessAssetsType.body)
                PrimaryButton(stringResource(R.string.sync_join_action), { choice = Choice.JOIN }, Modifier.fillMaxWidth())
                SecondaryButton(stringResource(R.string.sync_send_games), { choice = Choice.GAMES }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun JoinContent(onJoin: (QrPayload) -> Unit) {
    var foreign by remember { mutableStateOf(false) }
    var joined by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(Spacing.m), Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(if (foreign) R.string.sync_scan_foreign else R.string.sync_scan_hint), style = ChessAssetsType.body)
        QrScanner(
            onText = { text ->
                val qr = QrPayload.parse(text)
                foreign = qr == null
                if (qr != null && !joined) {
                    joined = true
                    onJoin(qr)
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }
}

/** The connection status; the tournament screen may show it too. */
@Composable
fun SyncBanner(state: SyncState, modifier: Modifier = Modifier) {
    val text = when (state.status) {
        LinkStatus.IDLE -> return
        LinkStatus.HOSTING -> stringResource(R.string.sync_status_hosting)
        LinkStatus.SEARCHING -> stringResource(R.string.sync_status_searching, state.sessionName)
        LinkStatus.WAITING_APPROVAL -> stringResource(R.string.sync_status_waiting)
        LinkStatus.CONNECTED -> stringResource(if (state.isDeputy) R.string.sync_status_deputy else R.string.sync_status_viewer)
        LinkStatus.RECONNECTING -> stringResource(R.string.sync_status_reconnecting)
        LinkStatus.HOST_CHANGED -> stringResource(R.string.sync_status_host_changed)
        LinkStatus.REJECTED -> stringResource(R.string.sync_status_rejected)
        LinkStatus.DONE -> pluralStringResource(R.plurals.sync_games_received, state.gamesReceived, state.gamesReceived)
        LinkStatus.FAILED -> when (state.error) {
            TransportEvent.NO_PLAY_SERVICES -> stringResource(R.string.sync_error_play_services)
            else -> stringResource(R.string.sync_error, state.error.orEmpty())
        }
    }
    val failed = state.status == LinkStatus.FAILED || state.status == LinkStatus.REJECTED
    Surface(modifier.fillMaxWidth(), color = ChessAssetsTheme.colors.surfaceRaised) {
        Text(
            text,
            style = ChessAssetsType.body,
            color = if (failed) ChessAssetsTheme.colors.danger else ChessAssetsTheme.colors.text,
            modifier = Modifier.padding(Spacing.m).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun GuestContent(
    state: SyncState,
    opened: Boolean,
    onOpen: (String) -> Unit,
    onTakeOver: () -> Unit,
    onScanAgain: () -> Unit,
    onLeave: () -> Unit,
) {
    val id = state.tournamentId
    LaunchedEffect(state.synced) {
        if (state.synced && !opened && id != null) onOpen(id.value)
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.s)) {
        SyncBanner(state)
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.s)) {
            if (state.synced && id != null) {
                PrimaryButton(stringResource(R.string.sync_open_tournament), { onOpen(id.value) }, Modifier.fillMaxWidth())
            }
            if (state.synced && state.status == LinkStatus.RECONNECTING) {
                SecondaryButton(stringResource(R.string.sync_take_over), onTakeOver, Modifier.fillMaxWidth())
            }
            if (state.status in setOf(LinkStatus.HOST_CHANGED, LinkStatus.REJECTED, LinkStatus.FAILED, LinkStatus.DONE)) {
                SecondaryButton(stringResource(R.string.sync_scan_again), onScanAgain, Modifier.fillMaxWidth())
            }
            SecondaryButton(stringResource(R.string.sync_leave), onLeave, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun GamesContent(games: List<SavedGame>, onSend: (pgn: String, sessionName: String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var sending by rememberSaveable { mutableStateOf(false) }
    val sessionName = stringResource(R.string.sync_games_session)
    if (sending) {
        PermissionGate(camera = false) {
            LaunchedEffect(Unit) {
                onSend(games.filter { it.id.value in selected }.joinToString("\n\n") { it.pgn }, sessionName)
                sending = false
            }
        }
        return
    }
    if (games.isEmpty()) return EmptyState(stringResource(R.string.sync_no_games))
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            items(games, key = { it.id.value }) { game ->
                val checked = game.id.value in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.touchTarget)
                        .toggleable(checked, role = Role.Checkbox) {
                            selected = if (it) selected + game.id.value else selected - game.id.value
                        }
                        .padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    Arrangement.spacedBy(Spacing.s),
                    Alignment.CenterVertically,
                ) {
                    Checkbox(checked, onCheckedChange = null)
                    Text(stringResource(R.string.sync_game_players, game.white, game.black), style = ChessAssetsType.body)
                }
            }
        }
        PrimaryButton(
            pluralStringResource(R.plurals.sync_send_count, selected.size, selected.size),
            { sending = true },
            Modifier.fillMaxWidth().padding(Spacing.m),
            enabled = selected.isNotEmpty(),
        )
    }
}
