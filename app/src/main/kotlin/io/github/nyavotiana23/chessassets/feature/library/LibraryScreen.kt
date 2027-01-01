package io.github.nyavotiana23.chessassets.feature.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.feature.analysis.shareText
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.DestructiveButton
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.InputField
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import io.github.nyavotiana23.chessassets.ui.designsystem.notation
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onAction: (LibraryAction) -> Unit,
    onBack: () -> Unit,
    onOpen: (gameId: String) -> Unit,
    onAnalysis: () -> Unit,
    onSend: (pgn: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val exported = stringResource(R.string.library_exported)
    val failed = stringResource(R.string.library_export_failed)
    // The games to write once the user has chosen the file: all shown, or one.
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-chess-pgn")) { uri: Uri? ->
        val id = exporting
        val games = state.rows.map { it.game }.filter { id == ALL || it.id.value == id }
        if (uri == null || games.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                        it.write(exportPgn(games).toByteArray())
                    }
                }.isSuccess
            }
            snackbar.showSnackbar(if (written) exported else failed)
        }
    }
    var renaming by remember { mutableStateOf<SavedGame?>(null) }
    var deleting by remember { mutableStateOf<GameId?>(null) }

    ScreenScaffold(stringResource(R.string.home_library), onBack) {
        if (!state.loading && state.total == 0) {
            EmptyState(
                stringResource(R.string.library_empty),
                photo = R.drawable.photo_library,
                actionLabel = stringResource(R.string.library_import),
                onAction = onAnalysis,
            )
        } else if (!state.loading) {
            Filters(state, onAction)
            TextButton(
                stringResource(R.string.library_export_all),
                {
                    exporting = ALL
                    create.launch("games.pgn")
                },
                Modifier.padding(horizontal = Spacing.m),
                enabled = state.rows.isNotEmpty(),
            )
            if (state.rows.isEmpty()) EmptyState(stringResource(R.string.library_no_match))
            LazyColumn(Modifier.weight(1f)) {
                items(state.rows, key = { it.game.id.value }) { row ->
                    GameRow(
                        row,
                        onOpen = { onOpen(row.game.id.value) },
                        onRename = { renaming = row.game },
                        onExport = {
                            exporting = row.game.id.value
                            create.launch(fileName(row.game))
                        },
                        onShare = { context.shareText(row.game.pgn) },
                        onSend = { onSend(row.game.pgn) },
                        onDelete = { deleting = row.game.id },
                    )
                    HorizontalDivider()
                }
            }
        }
        SnackbarHost(snackbar)
    }

    renaming?.let { game ->
        RenameDialog(game, { renaming = null }) { white, black ->
            renaming = null
            onAction(LibraryAction.Rename(game.id, white, black))
        }
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.library_delete_question)) },
            confirmButton = {
                DestructiveButton(stringResource(R.string.action_delete), {
                    deleting = null
                    onAction(LibraryAction.Delete(id))
                })
            },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), { deleting = null }) },
        )
    }
}

private const val ALL = "*"

private fun fileName(game: SavedGame): String = "${game.white}-${game.black}".replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").take(60) + ".pgn"

@Composable
private fun sourceName(source: GameSource): String = stringResource(
    when (source) {
        GameSource.LOCAL -> R.string.library_source_local
        GameSource.BOT -> R.string.library_source_bot
        GameSource.IMPORT -> R.string.library_source_import
        GameSource.SYNC -> R.string.library_source_sync
        GameSource.TOURNAMENT -> R.string.library_source_tournament
    },
)

@Composable
private fun resultName(result: ResultFilter): String = when (result) {
    ResultFilter.WHITE_WINS -> "1-0"
    ResultFilter.BLACK_WINS -> "0-1"
    ResultFilter.DRAW -> "½-½"
    ResultFilter.UNFINISHED -> stringResource(R.string.library_unfinished)
}

@Composable
private fun Filters(state: LibraryUiState, onAction: (LibraryAction) -> Unit) {
    val filter = state.filter

    fun set(change: LibraryFilter) = onAction(LibraryAction.Filter(change))
    InputField(
        filter.query,
        { set(filter.copy(query = it)) },
        stringResource(R.string.library_search),
        Modifier.padding(horizontal = Spacing.m),
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.m),
        Arrangement.spacedBy(Spacing.xs),
    ) {
        Choice(stringResource(R.string.library_source), GameSource.entries, filter.source, { sourceName(it) }) {
            set(filter.copy(source = it))
        }
        Choice(stringResource(R.string.library_result), ResultFilter.entries, filter.result, { resultName(it) }) {
            set(filter.copy(result = it))
        }
        if (state.openings.isNotEmpty()) {
            Choice(stringResource(R.string.library_opening), state.openings, filter.opening, { it }) {
                set(filter.copy(opening = it))
            }
        }
    }
}

/** A chip opening a menu of values; "All" clears it. */
@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected != null, { open = true }, { Text(if (selected == null) title else label(selected)) })
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.library_all)) }, {
                open = false
                onSelect(null)
            })
            options.forEach { option ->
                DropdownMenuItem({ Text(label(option)) }, {
                    open = false
                    onSelect(option)
                })
            }
        }
    }
}

@Composable
private fun GameRow(
    row: LibraryRow,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onSend: () -> Unit,
    onDelete: () -> Unit,
) {
    val game = row.game
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = Spacing.m, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${game.white} – ${game.black}  ${game.result?.notation ?: "*"}", style = ChessAssetsType.titleM)
            val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(game.createdAt))
            Text(
                listOfNotNull(date, sourceName(game.source), row.opening).joinToString(" · "),
                color = ChessAssetsTheme.colors.textMuted,
                style = ChessAssetsType.label,
            )
        }
        Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more)) }
            DropdownMenu(menu, { menu = false }) {
                @Composable
                fun item(text: Int, action: () -> Unit) = DropdownMenuItem({ Text(stringResource(text)) }, {
                    menu = false
                    action()
                })
                item(R.string.library_rename, onRename)
                item(R.string.library_export, onExport)
                item(R.string.library_share, onShare)
                item(R.string.sync_send_to_phone, onSend)
                item(R.string.action_delete, onDelete)
            }
        }
    }
}

@Composable
private fun RenameDialog(game: SavedGame, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var white by rememberSaveable(game.id.value) { mutableStateOf(game.white) }
    var black by rememberSaveable(game.id.value) { mutableStateOf(game.black) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(white, { white = it }, label = { Text(stringResource(R.string.library_white)) }, singleLine = true)
                OutlinedTextField(black, { black = it }, label = { Text(stringResource(R.string.library_black)) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(stringResource(R.string.action_save), { onSave(white, black) }) },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}
