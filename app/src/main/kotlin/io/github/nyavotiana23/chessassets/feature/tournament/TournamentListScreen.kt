package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.PairingSystemId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentStatus
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.SegmentedControl
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reads a picked document as text; null when the file cannot be opened. */
suspend fun android.content.Context.readText(uri: android.net.Uri, context: CoroutineContext = Dispatchers.IO): String? =
    withContext(context) { runCatching { contentResolver.openInputStream(uri)?.use { it.reader().readText() } }.getOrNull() }

@Composable
fun TournamentListRoute(viewModel: TournamentListViewModel, onBack: () -> Unit, onNew: () -> Unit, onOpen: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.effects.collect {
            when (it) {
                is ListEffect.Open -> onOpen(it.id)
                is ListEffect.ImportFailed -> snackbar.showSnackbar(resources.getString(R.string.t_import_failed, it.reason))
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { viewModel.onAction(ListAction.ImportTrf(context.readText(uri).orEmpty())) }
    }
    TournamentListScreen(state, viewModel::onAction, onBack, onNew, onOpen, { picker.launch(arrayOf("*/*")) }, snackbar)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TournamentListScreen(
    state: ListUiState,
    onAction: (ListAction) -> Unit,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onOpen: (String) -> Unit,
    onImport: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    var deleting by remember { mutableStateOf<TournamentSummary?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.t_title), style = ChessAssetsType.titleL) },
                navigationIcon = {
                    IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = { IconButton(onImport) { Icon(Icons.Rounded.FileUpload, stringResource(R.string.t_import_trf)) } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.t_new)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = Spacing.m)) {
            SegmentedControl(
                ListTab.entries,
                state.tab,
                label = {
                    stringResource(
                        when (it) {
                            ListTab.ACTIVE -> R.string.t_tab_active
                            ListTab.FINISHED -> R.string.t_tab_finished
                            ListTab.ARCHIVED -> R.string.t_tab_archived
                        },
                    )
                },
                onSelect = { onAction(ListAction.SelectTab(it)) },
            )
            var query by rememberSaveable { mutableStateOf("") }
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onAction(ListAction.Search(it))
                },
                label = { Text(stringResource(R.string.t_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
            )
            if (!state.loading && state.items.isEmpty()) {
                EmptyState(
                    stringResource(
                        when (state.tab) {
                            ListTab.ACTIVE -> R.string.t_empty_active
                            ListTab.FINISHED -> R.string.t_empty_finished
                            ListTab.ARCHIVED -> R.string.t_empty_archived
                        },
                    ),
                )
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                contentPadding = PaddingValues(bottom = Spacing.xxl * 2),
            ) {
                items(state.items, key = { it.id.value }) { item ->
                    SummaryCard(item, onClick = { onOpen(item.id.value) }, onAction = onAction, onDelete = { deleting = item })
                }
            }
        }
    }
    deleting?.let { item ->
        ConfirmDialog(
            title = stringResource(R.string.t_delete_title),
            text = stringResource(R.string.t_delete_text, item.name),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                onAction(ListAction.Delete(item.id))
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun SummaryCard(item: TournamentSummary, onClick: () -> Unit, onAction: (ListAction) -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Card(onClick, Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = ChessAssetsTheme.colors.surface)) {
        Row(Modifier.padding(start = Spacing.m, top = Spacing.xs, bottom = Spacing.xs)) {
            Column(Modifier.weight(1f).padding(vertical = Spacing.xxs)) {
                Text(item.name, style = ChessAssetsType.titleM)
                val round = if (item.status == TournamentStatus.DRAFT) {
                    stringResource(R.string.t_not_started)
                } else {
                    stringResource(R.string.t_round_of, item.currentRound, item.totalRounds)
                }
                Text(
                    "${stringResource(
                        item.system.title,
                    )} · $round · ${pluralStringResource(R.plurals.t_players_count, item.playerCount, item.playerCount)}",
                    style = ChessAssetsType.bodyS,
                    color = ChessAssetsTheme.colors.textMuted,
                )
            }
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.t_options)) }
            DropdownMenu(menu, { menu = false }) {
                fun pick(action: () -> Unit) {
                    menu = false
                    action()
                }
                DropdownMenuItem(
                    { Text(stringResource(R.string.t_duplicate)) },
                    { pick { onAction(ListAction.Duplicate(item.id)) } },
                )
                DropdownMenuItem(
                    { Text(stringResource(if (item.archived) R.string.t_unarchive else R.string.t_archive)) },
                    { pick { onAction(ListAction.Archive(item.id, !item.archived)) } },
                )
                DropdownMenuItem({ Text(stringResource(R.string.action_delete)) }, { pick(onDelete) })
            }
        }
    }
}

@Preview
@Composable
private fun TournamentListPreview() {
    val item = TournamentSummary(
        TournamentId("1"),
        "Club Open",
        PairingSystemId.SWISS_DUTCH,
        TournamentStatus.RUNNING,
        4,
        7,
        32,
        false,
        0,
    )
    ChessAssetsTheme { TournamentListScreen(ListUiState(false, items = listOf(item)), {}, {}, {}, {}, {}) }
}
