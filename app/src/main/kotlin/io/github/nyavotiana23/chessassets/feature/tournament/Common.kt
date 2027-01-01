package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.tournament.TournamentCommand
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton

/** A table of text, also used for the image and PDF exports. */
data class Table(val headers: List<String>, val rows: List<List<String>>, val widths: List<Int>)

/**
 * The first [frozen] columns stay put, the others scroll horizontally (DESIGN §4). Widths are in dp
 * at font scale 1 and grow with the font.
 */
@Composable
fun DataTable(table: Table, modifier: Modifier = Modifier, frozen: Int = 2, onRowClick: ((Int) -> Unit)? = null) {
    val scroll = rememberScrollState()
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)

    @Composable
    fun row(cells: List<String>, header: Boolean, rowModifier: Modifier) {
        Row(rowModifier.fillMaxWidth().heightIn(min = Sizes.touchTarget), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun cell(column: Int) = Text(
                cells[column],
                Modifier.width((table.widths[column] * scale).dp).padding(horizontal = Spacing.xxs),
                style = if (header) ChessAssetsType.label else ChessAssetsType.bodyS,
                color = if (header) ChessAssetsTheme.colors.textMuted else ChessAssetsTheme.colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.padding(start = Spacing.xs)) { repeat(frozen) { cell(it) } }
            Box(Modifier.weight(1f).horizontalScroll(scroll)) {
                Row { for (column in frozen until cells.size) cell(column) }
            }
        }
    }

    Column(modifier) {
        row(table.headers, header = true, Modifier)
        HorizontalDivider()
        LazyColumn {
            items(table.rows.size) { index ->
                val click = onRowClick?.let { Modifier.clickable { it(index) } } ?: Modifier
                row(table.rows[index], header = false, click)
                HorizontalDivider()
            }
        }
    }
}

/** Drags a row of a list; [modifier] is the draggableHandle. Screen readers and switches move the row by actions instead. */
@Composable
fun DragHandle(index: Int, lastIndex: Int, onMove: (to: Int) -> Unit, modifier: Modifier) {
    val up = stringResource(R.string.t_move_up)
    val down = stringResource(R.string.t_move_down)
    fun move(label: String, to: Int) = CustomAccessibilityAction(label) {
        onMove(to)
        true
    }.takeIf { to in 0..lastIndex }
    val actions = listOfNotNull(move(up, index - 1), move(down, index + 1))
    IconButton({}, modifier.semantics { customActions = actions }) {
        Icon(Icons.Rounded.DragHandle, stringResource(R.string.t_drag))
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = stringResource(R.string.action_ok),
    dismissLabel: String = stringResource(R.string.action_cancel),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(confirmLabel, onConfirm) },
        dismissButton = { TextButton(dismissLabel, onDismiss) },
    )
}

/** A dialog listing choices, one per line. */
@Composable
fun <T> ChoiceDialog(title: String, options: List<T>, label: @Composable (T) -> String, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                items(options.size) { index ->
                    val option = options[index]
                    Text(
                        label(option),
                        Modifier.fillMaxWidth().clickable { onPick(option) }.heightIn(min = Sizes.touchTarget).padding(Spacing.s),
                        style = ChessAssetsType.body,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}

@Composable
fun FinishDialog(visible: Boolean, onAction: (DetailAction) -> Unit, onDismiss: () -> Unit) {
    if (!visible) return
    ConfirmDialog(
        stringResource(R.string.t_finish),
        stringResource(R.string.t_finish_text),
        {
            onDismiss()
            onAction(DetailAction.Execute(TournamentCommand.Finish))
        },
        onDismiss,
    )
}
