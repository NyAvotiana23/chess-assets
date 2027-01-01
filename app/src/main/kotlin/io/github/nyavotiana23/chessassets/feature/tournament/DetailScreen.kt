package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.feature.sync.SyncBanner
import io.github.nyavotiana23.chessassets.sync.SyncRole
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.isExpandedWidth
import kotlinx.coroutines.launch

enum class DetailTab { PLAYERS, ROUNDS, STANDINGS, MORE }

/** Where the clock records the result; [board] is the game index when [matchId] is set. */
data class ClockPairing(val tournamentId: String, val round: Int?, val board: Int, val matchId: String? = null)

/** A null pairing opens a clock that records nothing. */
typealias OpenClock = (timeControlJson: String?, pairing: ClockPairing?) -> Unit

/** Editing [player] (null = a new one). */
data class PlayerFormTarget(val player: PlayerId?)

@Composable
fun DetailRoute(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    onSettings: (String) -> Unit,
    onClock: OpenClock,
    onSync: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    var savedPlayers by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        viewModel.effects.collect {
            val message = when (it) {
                is DetailEffect.Failed -> resources.errorMessage(it.error)
                is DetailEffect.PlayerSaved -> {
                    savedPlayers++
                    resources.getString(R.string.t_saved, it.name)
                }
                is DetailEffect.Imported -> resources.getString(R.string.t_imported, it.added, it.skipped)
                DetailEffect.ProposalNotSent -> resources.getString(R.string.t_sync_not_sent)
                is DetailEffect.ImportFailed -> resources.getString(R.string.t_import_players_failed, it.reason)
                is DetailEffect.Corrected -> resources.getString(R.string.t_corrected)
            }
            val undo = (it as? DetailEffect.Corrected)?.undo
            snackbar.currentSnackbarData?.dismiss()
            // Not awaited: the next effect must not queue behind the snackbar.
            launch {
                val answer = snackbar.showSnackbar(
                    message,
                    actionLabel = undo?.let { resources.getString(R.string.t_undo) },
                    duration = SnackbarDuration.Short,
                )
                if (undo != null && answer == SnackbarResult.ActionPerformed) viewModel.onAction(DetailAction.Execute(undo))
            }
        }
    }
    DetailScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onSettings = { onSettings(viewModel.id.value) },
        onClock = onClock,
        onSync = { onSync(viewModel.id.value) },
        snackbar = snackbar,
        savedPlayers = savedPlayers,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    state: DetailUiState,
    onAction: (DetailAction) -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onClock: OpenClock,
    onSync: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    savedPlayers: Int = 0,
    initialTab: DetailTab = DetailTab.PLAYERS,
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var formPlayer by rememberSaveable { mutableStateOf<String?>(null) }
    val tournament = state.tournament

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tournament?.config?.name.orEmpty(), style = ChessAssetsType.titleL, maxLines = 1) },
                navigationIcon = {
                    IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (tournament == null) {
            if (!state.loading) EmptyState(stringResource(R.string.t_err_not_found), Modifier.padding(padding))
            return@Scaffold
        }
        val knockout = tournament.config.system == PairingSystemId.KNOCKOUT
        Column(Modifier.fillMaxSize().padding(padding)) {
            SyncStatus(state, onSync)
            PrimaryTabRow(tab.ordinal) {
                DetailTab.entries.forEach {
                    val label = when (it) {
                        DetailTab.PLAYERS -> R.string.t_tab_players
                        DetailTab.ROUNDS -> if (knockout) R.string.t_tab_bracket else R.string.t_tab_rounds
                        DetailTab.STANDINGS -> R.string.t_tab_standings
                        DetailTab.MORE -> R.string.t_tab_more
                    }
                    // The text slot pads by 16 dp, which cuts "Classement" on a phone.
                    Tab(tab == it, { tab = it }, Modifier.height(Sizes.touchTarget)) {
                        Text(
                            stringResource(label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    DetailTab.PLAYERS -> PlayersTab(tournament, state.readOnly, onAction, onEdit = { formPlayer = it?.value ?: NEW_PLAYER })
                    DetailTab.ROUNDS -> when {
                        knockout -> BracketTab(state, onAction, onClock)
                        isExpandedWidth() -> Row {
                            Box(Modifier.weight(1f)) { RoundsTab(state, onAction, onClock) }
                            VerticalDivider()
                            Box(Modifier.weight(1f)) { StandingsTab(state, onAction) }
                        }
                        else -> RoundsTab(state, onAction, onClock)
                    }
                    DetailTab.STANDINGS -> StandingsTab(state, onAction)
                    DetailTab.MORE -> MoreTab(state, onAction, onSettings, onSync)
                }
            }
        }
    }

    val target = formPlayer
    if (tournament != null && target != null) {
        BackHandler { formPlayer = null }
        PlayerForm(
            tournament = tournament,
            player = tournament.players[PlayerId(target)],
            savedPlayers = savedPlayers,
            snackbar = snackbar,
            onAction = onAction,
            onClose = { formPlayer = null },
        )
    }
    state.prompt?.let { if (tournament != null) PromptDialog(it, tournament, onAction) }
}

private const val NEW_PLAYER = "new"

/** The session banner, and what still waits for the host (PRD F3). */
@Composable
private fun SyncStatus(state: DetailUiState, onSync: () -> Unit) {
    val sync = state.sync
    if (sync.role == SyncRole.NONE) return
    SyncBanner(sync)
    val rejected = sync.lastDecision?.takeUnless { it.accepted }
    if (state.readOnly && rejected != null) {
        Text(
            if (rejected.game.matchId == null) {
                stringResource(R.string.t_sync_rejected, rejected.game.board, rejected.game.round)
            } else {
                stringResource(R.string.t_sync_rejected_ko, rejected.game.board + 1, rejected.game.round)
            },
            Modifier.padding(horizontal = Spacing.m),
            color = ChessAssetsTheme.colors.danger,
        )
    }
    if (sync.role == SyncRole.HOST && sync.proposals.isNotEmpty()) {
        SecondaryButton(
            pluralStringResource(R.plurals.t_sync_proposals, sync.proposals.size, sync.proposals.size),
            onSync,
            Modifier.fillMaxWidth().padding(horizontal = Spacing.m),
        )
    }
}

@Composable
private fun PromptDialog(prompt: Prompt, tournament: TournamentState, onAction: (DetailAction) -> Unit) {
    val confirm = { onAction(DetailAction.ConfirmPrompt) }
    val dismiss = { onAction(DetailAction.DismissPrompt) }
    when (prompt) {
        is Prompt.Duplicate -> ConfirmDialog(
            stringResource(R.string.t_duplicate_title),
            stringResource(R.string.t_duplicate_text, prompt.name),
            confirm,
            dismiss,
            confirmLabel = stringResource(R.string.t_add_anyway),
        )
        is Prompt.Warnings -> ConfirmDialog(
            stringResource(R.string.t_warn_title),
            prompt.warnings.map { stringResource(it.title) }.joinToString("\n"),
            confirm,
            dismiss,
            confirmLabel = stringResource(R.string.t_confirm),
        )
        is Prompt.Correction -> ConfirmDialog(
            stringResource(R.string.t_correct_title),
            stringResource(R.string.t_correct_text, prompt.round),
            confirm,
            dismiss,
            confirmLabel = stringResource(R.string.t_confirm),
        )
        is Prompt.Withdraw -> ConfirmDialog(
            stringResource(R.string.t_forfeit_title),
            stringResource(
                R.string.t_forfeit_text,
                prompt.players.mapNotNull { tournament.players[it]?.fullName }.joinToString(),
                prompt.fromRound,
            ),
            confirm,
            dismiss,
            confirmLabel = stringResource(R.string.t_withdraw),
            dismissLabel = stringResource(R.string.t_keep_playing),
        )
    }
}

@Preview
@Composable
private fun DetailPreview() {
    val tournament = TournamentState(TournamentId("1"))
    ChessAssetsTheme { DetailScreen(DetailUiState(false, tournament), {}, {}, {}, { _, _ -> }, {}) }
}
