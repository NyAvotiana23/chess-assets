package io.github.nyavotiana23.chessassets.feature.openings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.BookMove
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.feature.settings.QuickSettingsButton
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.MoveStrip
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

private val WHITE_WINS = Color(0xFFECE9E2)
private val DRAWS = Color(0xFF8A8A8A)
private val BLACK_WINS = Color(0xFF2B2B2B)

/** The board never takes more than this share of a portrait screen, so the moves stay visible. */
private const val BOARD_SHARE = 0.55f

/** Where the explorer leads (PRD F5.7). */
data class ExplorerLinks(val analyse: () -> Unit = {}, val bot: () -> Unit = {}, val play: () -> Unit = {}, val settings: () -> Unit = {})

@Composable
fun ExplorerScreen(state: ExplorerUiState, onAction: (ExplorerAction) -> Unit, links: ExplorerLinks, onBack: () -> Unit) {
    ScreenScaffold(stringResource(R.string.home_openings), onBack, actions = { QuickSettingsButton(links.settings) }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val appearance = BoardAppearance.from(LocalAppSettings.current)
            val board: @Composable (Modifier) -> Unit = { modifier ->
                ChessBoard(state.board, appearance, { onAction(ExplorerAction.Board(it)) }, modifier)
            }
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    board(Modifier.fillMaxHeight())
                    Column(Modifier.weight(1f)) {
                        Title(state)
                        Panel(state, onAction, links, Modifier.weight(1f))
                    }
                }
            } else {
                val boardHeight = maxHeight * BOARD_SHARE
                Column(Modifier.fillMaxSize()) {
                    Title(state)
                    Box(Modifier.fillMaxWidth(), Alignment.Center) { board(Modifier.heightIn(max = boardHeight)) }
                    Panel(state, onAction, links, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Title(state: ExplorerUiState) {
    val title = state.name ?: stringResource(if (state.atStart) R.string.openings_start_position else R.string.openings_unnamed)
    Text(
        listOfNotNull(state.eco, title).joinToString(" · "),
        Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xxs).semantics { heading() },
        maxLines = 2,
        style = ChessAssetsType.titleM,
    )
}

@Composable
private fun Panel(state: ExplorerUiState, onAction: (ExplorerAction) -> Unit, links: ExplorerLinks, modifier: Modifier) {
    Column(modifier) {
        MoveStrip(state.tree, state.current, { onAction(ExplorerAction.GoTo(it)) })
        Controls(state, onAction)
        LazyColumn(Modifier.weight(1f)) {
            if (state.error) item { Note(stringResource(R.string.openings_error)) }
            if (state.outOfBook) item { Note(stringResource(R.string.openings_out_of_book)) }
            items(state.rows, key = { it.move.uci }) { row -> Continuation(row) { onAction(ExplorerAction.Play(row.move)) } }
            item { Actions(state, onAction, links) }
        }
        PrimaryButton(
            stringResource(R.string.openings_analyse),
            links.analyse,
            Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xxs),
        )
    }
}

@Composable
private fun Controls(state: ExplorerUiState, onAction: (ExplorerAction) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        IconButton({ onAction(ExplorerAction.Start) }, enabled = !state.atStart) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.openings_first))
        }
        IconButton({ onAction(ExplorerAction.Back) }, enabled = !state.atStart) {
            Icon(Icons.AutoMirrored.Rounded.NavigateBefore, stringResource(R.string.openings_previous))
        }
        IconButton({ onAction(ExplorerAction.Forward) }, enabled = !state.atEnd) {
            Icon(Icons.AutoMirrored.Rounded.NavigateNext, stringResource(R.string.openings_next))
        }
        IconButton({ onAction(ExplorerAction.End) }, enabled = !state.atEnd) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.openings_last))
        }
        IconButton({ onAction(ExplorerAction.Flip) }) {
            Icon(Icons.Rounded.SwapVert, stringResource(R.string.openings_flip))
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(Spacing.m),
        ChessAssetsTheme.colors.textMuted,
        style = ChessAssetsType.body,
    )
}

@Composable
private fun Continuation(row: ContinuationRow, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget).clickable(onClick = onClick).padding(horizontal = Spacing.m),
        Arrangement.spacedBy(Spacing.s),
        Alignment.CenterVertically,
    ) {
        Text(row.san, Modifier.width(72.dp), style = ChessAssetsType.monoMove)
        if (row.stats.games > 0) {
            Column(Modifier.width(72.dp)) {
                Text(stringResource(R.string.openings_games, row.stats.games), style = ChessAssetsType.bodyS)
                if (row.stats.averageRating > 0) {
                    Text(
                        stringResource(R.string.openings_rating, row.stats.averageRating),
                        color = ChessAssetsTheme.colors.textMuted,
                        style = ChessAssetsType.label,
                    )
                }
            }
            ResultBar(row.stats, Modifier.weight(1f))
        } else {
            val lines = pluralStringResource(R.plurals.openings_lines, row.lines, row.lines)
            Text(lines, Modifier.weight(1f), ChessAssetsTheme.colors.textMuted, style = ChessAssetsType.bodyS)
        }
        row.eval?.let {
            Text(
                it,
                Modifier.background(ChessAssetsTheme.colors.surfaceRaised).padding(horizontal = Spacing.xs),
                style = ChessAssetsType.label,
            )
        }
    }
}

/** The percentage of a narrower part of the bar does not fit in it; the description still has it. */
private const val MIN_LABELLED_SHARE = 12

/** White wins, draws, Black wins, in percent. */
@Composable
private fun ResultBar(stats: BookMove, modifier: Modifier) {
    val shares = listOf(stats.white, stats.draws, stats.black).map { (it * 100 / stats.games).toInt() }
    val description = stringResource(R.string.openings_results, shares[0], shares[1], shares[2])
    Row(modifier.height(20.dp).semantics { contentDescription = description }) {
        listOf(stats.white to WHITE_WINS, stats.draws to DRAWS, stats.black to BLACK_WINS).forEachIndexed { i, (count, color) ->
            if (count > 0) {
                Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(color), Alignment.Center) {
                    if (shares[i] >= MIN_LABELLED_SHARE) {
                        Text("${shares[i]}", color = if (i == 0) Color.Black else Color.White, style = ChessAssetsType.label, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(state: ExplorerUiState, onAction: (ExplorerAction) -> Unit, links: ExplorerLinks) {
    Column(Modifier.padding(Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SecondaryButton(
                stringResource(if (state.saved) R.string.openings_unsave else R.string.openings_save),
                { onAction(ExplorerAction.ToggleSaved) },
            )
            SecondaryButton(stringResource(R.string.openings_play_bot), links.bot)
            SecondaryButton(stringResource(R.string.openings_play_local), links.play)
        }
        val engine = stringResource(R.string.openings_engine)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.s), Alignment.CenterVertically) {
            Text(engine, Modifier.weight(1f), style = ChessAssetsType.body)
            state.engineEval?.let { Text(it, style = ChessAssetsType.monoMove) }
            Switch(state.engineOn, { onAction(ExplorerAction.ToggleEngine) }, Modifier.semantics { contentDescription = engine })
        }
        if (state.engineError) Note(stringResource(R.string.openings_engine_error))
    }
}

@Preview
@Composable
private fun ExplorerPreview() {
    val move = requireNotNull(Move.parse("e2e4"))
    val row = ContinuationRow(move, "e4", 1200, BookMove("e2e4", 0, 0, 0, 0), "+0.3")
    ExplorerScreen(ExplorerUiState(rows = listOf(row), loaded = true), {}, ExplorerLinks(), {})
}
