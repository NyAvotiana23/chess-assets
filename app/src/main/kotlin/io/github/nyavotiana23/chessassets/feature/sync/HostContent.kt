package io.github.nyavotiana23.chessassets.feature.sync

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.knockoutNextGame
import io.github.nyavotiana23.chessassets.sync.Guest
import io.github.nyavotiana23.chessassets.sync.GuestRole
import io.github.nyavotiana23.chessassets.sync.Proposal
import io.github.nyavotiana23.chessassets.sync.SyncState
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import io.github.nyavotiana23.chessassets.ui.designsystem.notation

private val QR_SIZE = 256.dp

@Composable
internal fun HostContent(state: SyncState, viewModel: SyncViewModel, onStop: () -> Unit) {
    val tournament by viewModel.shared.collectAsStateWithLifecycle()
    val session = viewModel.session
    var handover by remember { mutableStateOf<Guest?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.l),
        Arrangement.spacedBy(Spacing.s),
    ) {
        SyncBanner(state)
        state.qr?.let { QrCard(it.format(), state.sessionName, Modifier.align(Alignment.CenterHorizontally)) }

        if (state.proposals.isNotEmpty()) SectionHeader(stringResource(R.string.sync_proposals))
        state.proposals.forEach { proposal ->
            ProposalRow(proposal, tournament) { session.decide(proposal, it) }
        }

        if (state.tournamentId != null) {
            SectionHeader(stringResource(R.string.sync_guests))
            if (state.guests.isEmpty()) {
                Text(stringResource(R.string.sync_no_guests), Modifier.padding(horizontal = Spacing.m), style = ChessAssetsType.body)
            }
            state.guests.forEach { guest ->
                GuestRow(
                    guest = guest,
                    onRole = { session.accept(guest.peer, it) },
                    onReject = { session.reject(guest.peer) },
                    onAutoAccept = { session.setAutoAccept(guest.peer, it) },
                    onResend = { session.resend(guest.peer) },
                    onHandover = { handover = guest },
                )
                HorizontalDivider()
            }
        }
        SecondaryButton(stringResource(R.string.sync_stop), onStop, Modifier.fillMaxWidth().padding(horizontal = Spacing.m))
    }

    handover?.let { guest ->
        AlertDialog(
            onDismissRequest = { handover = null },
            title = { Text(stringResource(R.string.sync_handover)) },
            text = { Text(stringResource(R.string.sync_handover_confirm, guest.name)) },
            confirmButton = {
                TextButton(stringResource(R.string.action_ok), {
                    session.handover(guest.peer)
                    handover = null
                })
            },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), { handover = null }) },
        )
    }
}

/** Always black on white, so that it can be scanned in the dark theme (DESIGN §4). */
@Composable
private fun QrCard(text: String, sessionName: String, modifier: Modifier = Modifier) {
    val image = remember(text) {
        val matrix = encodeQr(text)
        val bitmap = createBitmap(matrix.width, matrix.height, Bitmap.Config.RGB_565)
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                bitmap[x, y] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }
        bitmap.asImageBitmap()
    }
    Surface(modifier.padding(Spacing.m), shape = MaterialTheme.shapes.medium, color = Color.White, contentColor = Color.Black) {
        Column(Modifier.padding(Spacing.m), Arrangement.spacedBy(Spacing.s), Alignment.CenterHorizontally) {
            Image(image, stringResource(R.string.sync_qr_description), Modifier.size(QR_SIZE), filterQuality = FilterQuality.None)
            Text(sessionName, style = ChessAssetsType.titleM)
        }
    }
}

/** White then Black; empty when the game is unknown. */
private fun TournamentState.playersOf(game: GameSlot): List<Player> {
    val (white, black) = if (game.matchId == null) {
        rounds.getOrNull(game.round - 1)?.boards?.find { it.number == game.board }?.let { it.white to it.black }
    } else {
        knockoutMatches.find { it.id == game.matchId }?.let { match ->
            (match.games.getOrNull(game.board) ?: knockoutNextGame(match, config.knockout, initialColor))?.let { it.white to it.black }
        }
    } ?: return emptyList()
    return listOfNotNull(players[white], players[black])
}

@Composable
private fun ProposalRow(proposal: Proposal, tournament: TournamentState?, onDecide: (Boolean) -> Unit) {
    val (round, board, matchId) = proposal.game
    val players = tournament?.playersOf(proposal.game).orEmpty()
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        Text(
            if (matchId == null) {
                stringResource(R.string.sync_proposal, round, board, proposal.result.notation, proposal.from)
            } else {
                stringResource(R.string.sync_proposal_ko, round, board + 1, proposal.result.notation, proposal.from)
            },
            style = ChessAssetsType.body,
        )
        if (players.size == 2) {
            Text(
                stringResource(R.string.sync_game_players, players[0].lastName, players[1].lastName),
                style = ChessAssetsType.body,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            PrimaryButton(stringResource(R.string.sync_accept), { onDecide(true) })
            SecondaryButton(stringResource(R.string.sync_reject), { onDecide(false) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuestRow(
    guest: Guest,
    onRole: (GuestRole) -> Unit,
    onReject: () -> Unit,
    onAutoAccept: (Boolean) -> Unit,
    onResend: () -> Unit,
    onHandover: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        Text(guest.name, style = ChessAssetsType.titleM)
        if (guest.role == null) Text(stringResource(R.string.sync_choose_role), style = ChessAssetsType.body)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.Center) {
            GuestRole.entries.forEach { role ->
                val label = stringResource(if (role == GuestRole.VIEWER) R.string.sync_viewer else R.string.sync_deputy)
                val description = stringResource(R.string.sync_role_of, label, guest.name)
                FilterChip(
                    selected = guest.role == role,
                    onClick = { onRole(role) },
                    label = { Text(label) },
                    modifier = Modifier.semantics { contentDescription = description },
                )
            }
            TextButton(stringResource(if (guest.role == null) R.string.sync_reject else R.string.sync_remove), onReject)
        }
        if (guest.role == GuestRole.DEPUTY) {
            val label = stringResource(R.string.sync_auto_accept)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = ChessAssetsType.body)
                Switch(guest.autoAccept, onAutoAccept, Modifier.semantics { contentDescription = label })
            }
        }
        if (guest.role != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                TextButton(stringResource(R.string.sync_resend), onResend)
                TextButton(stringResource(R.string.sync_handover), onHandover)
            }
        }
    }
}
