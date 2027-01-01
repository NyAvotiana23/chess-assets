package io.github.nyavotiana23.chessassets.feature.manual

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.settings.QuickSettingsButton
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.BoardUiState
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton

private val BOARD_WIDTH = 480.dp

/** Where a diagram of the manual can be opened (PRD F4.6). */
data class BoardLinks(val analyse: (fen: String) -> Unit = {}, val edit: (fen: String) -> Unit = {}, val settings: () -> Unit = {})

@Composable
fun LessonScreen(state: LessonUiState, onAction: (LessonAction) -> Unit, links: BoardLinks, onBack: () -> Unit) {
    val lesson = state.lesson
    ScreenScaffold(lesson?.title.orEmpty(), onBack, actions = { QuickSettingsButton(links.settings) }) {
        if (lesson == null) return@ScreenScaffold
        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(lesson.blocks) { index, block ->
                Column(Modifier.widthIn(max = BOARD_WIDTH).fillMaxWidth()) {
                    when (block) {
                        is Block.Text -> Text(markdown(block.text), Modifier.padding16(), style = ChessAssetsType.body)
                        is Block.Diagram -> state.diagrams[index]?.let { diagram ->
                            Diagram(block, diagram, links) { onAction(LessonAction.Step(index, it)) }
                        }
                        is Block.Exercise -> state.exercises[block.id]?.let { Exercise(block, it, links, onAction) }
                    }
                }
            }
            // Composed only when the end of the lesson scrolls into view: the lesson is read.
            item {
                LaunchedEffect(lesson.id) { onAction(LessonAction.ReachedEnd) }
                Spacer(Modifier.height(Spacing.l))
            }
        }
    }
}

@Composable
private fun Diagram(block: Block.Diagram, state: DiagramState, links: BoardLinks, onStep: (Int) -> Unit) {
    Board(state.board) {}
    block.caption?.let { Text(it, Modifier.padding16(), ChessAssetsTheme.colors.textMuted, style = ChessAssetsType.bodyS) }
    if (state.steps > 0) {
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
            IconButton({ onStep(state.step - 1) }, enabled = state.step > 0) {
                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, stringResource(R.string.manual_previous_move))
            }
            Text(
                state.san ?: stringResource(R.string.manual_start),
                Modifier.widthIn(min = 96.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = ChessAssetsType.monoMove,
            )
            IconButton({ onStep(state.step + 1) }, enabled = state.step < state.steps) {
                Icon(Icons.AutoMirrored.Rounded.NavigateNext, stringResource(R.string.manual_next_move))
            }
        }
    }
    Links(state.board.position.fen, links)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Exercise(block: Block.Exercise, state: ExerciseState, links: BoardLinks, onAction: (LessonAction) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        val turn = if (state.board.orientation == Side.WHITE) R.string.manual_white_to_move else R.string.manual_black_to_move
        val title = if (state.solvedBefore) R.string.manual_exercise_solved else R.string.manual_exercise
        Column(Modifier.padding16(), Arrangement.spacedBy(Spacing.xxs)) {
            Text(stringResource(title), style = ChessAssetsType.titleM)
            Text(block.prompt, style = ChessAssetsType.body)
            Text(stringResource(turn), color = ChessAssetsTheme.colors.textMuted, style = ChessAssetsType.bodyS)
        }
        Board(state.board) { onAction(LessonAction.Board(block.id, it)) }
        val feedback = when (state.status) {
            ExerciseStatus.IDLE -> null
            ExerciseStatus.WRONG -> R.string.manual_wrong to ChessAssetsTheme.colors.warning
            ExerciseStatus.SOLVED -> R.string.manual_correct to ChessAssetsTheme.colors.text
            ExerciseStatus.SHOWN -> R.string.manual_solution_shown to ChessAssetsTheme.colors.info
        }
        feedback?.let { (message, color) ->
            Text(
                stringResource(message),
                Modifier.padding16().semantics { liveRegion = LiveRegionMode.Polite },
                color,
                style = ChessAssetsType.titleM,
            )
        }
        FlowRow(Modifier.padding16(), Arrangement.spacedBy(Spacing.xs), Arrangement.spacedBy(Spacing.xs)) {
            if (state.status != ExerciseStatus.IDLE) {
                PrimaryButton(stringResource(R.string.manual_try_again), { onAction(LessonAction.Retry(block.id)) })
            }
            TextButton(stringResource(R.string.manual_show_solution), { onAction(LessonAction.ShowSolution(block.id)) })
        }
        Links(state.board.position.fen, links)
    }
}

@Composable
private fun Board(state: BoardUiState, onIntent: (BoardIntent) -> Unit) {
    // No auto-queen here: an exercise may ask for an underpromotion.
    val appearance = BoardAppearance.from(LocalAppSettings.current).copy(autoQueen = false)
    ChessBoard(state, appearance, onIntent, Modifier.fillMaxWidth())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Links(fen: String, links: BoardLinks) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.Center) {
        TextButton(stringResource(R.string.manual_open_analysis), { links.analyse(fen) })
        TextButton(stringResource(R.string.manual_open_editor), { links.edit(fen) })
    }
}

private fun Modifier.padding16() = padding(horizontal = Spacing.m, vertical = Spacing.xxs)

/** `**bold**`; paragraphs are already separated by blank lines. */
internal fun markdown(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part)
    }
}
