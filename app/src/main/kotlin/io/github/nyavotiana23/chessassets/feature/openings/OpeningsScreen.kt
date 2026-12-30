package io.github.nyavotiana23.chessassets.feature.openings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

/** Where the entry screen leads: the explorer on a line, a position, or the start. */
data class ExplorerTarget(val pgn: String? = null, val fen: String? = null, val label: String? = null)

@Composable
fun OpeningsScreen(state: OpeningsUiState, onAction: (OpeningsAction) -> Unit, onOpen: (ExplorerTarget) -> Unit, onBack: () -> Unit) {
    ScreenScaffold(stringResource(R.string.home_openings), onBack) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { onAction(OpeningsAction.Query(it)) },
            label = { Text(stringResource(R.string.openings_search)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m),
        )
        Row(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
            for (letter in 'A'..'E') {
                FilterChip(
                    selected = state.family == letter,
                    onClick = { onAction(OpeningsAction.Family(letter)) },
                    label = { Text(letter.toString()) },
                )
            }
        }
        PrimaryButton(
            stringResource(R.string.openings_from_start),
            { onOpen(ExplorerTarget()) },
            Modifier.fillMaxWidth().padding(horizontal = Spacing.m),
        )
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        when {
            state.error -> EmptyState(stringResource(R.string.openings_error))
            state.browsing && !state.loading && state.results.isEmpty() -> EmptyState(stringResource(R.string.openings_no_result))
            !state.browsing && state.repertoire.isEmpty() -> EmptyState(stringResource(R.string.openings_repertoire_empty))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (state.browsing) {
                items(state.results) { opening ->
                    ListItem(
                        headlineContent = { Text(opening.name) },
                        overlineContent = { Text(opening.eco) },
                        supportingContent = { Text(opening.pgn, maxLines = 1) },
                        modifier = Modifier.clickable { onOpen(ExplorerTarget(pgn = opening.pgn)) },
                    )
                }
            } else if (state.repertoire.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.openings_repertoire)) }
                items(state.repertoire, key = { it.fen }) { entry ->
                    ListItem(
                        headlineContent = { Text(entry.label) },
                        trailingContent = {
                            IconButton({ onAction(OpeningsAction.Remove(entry.fen)) }) {
                                Icon(Icons.Rounded.Delete, stringResource(R.string.openings_remove, entry.label))
                            }
                        },
                        modifier = Modifier.heightIn(min = Sizes.touchTarget)
                            .clickable { onOpen(ExplorerTarget(fen = entry.fen, label = entry.label)) },
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun OpeningsPreview() {
    OpeningsScreen(OpeningsUiState(), {}, {}, {})
}
