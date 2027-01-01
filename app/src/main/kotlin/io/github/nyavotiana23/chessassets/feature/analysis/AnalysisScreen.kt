package io.github.nyavotiana23.chessassets.feature.analysis

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.MoveClassification
import io.github.nyavotiana23.chessassets.core.chess.NodeId
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.settings.QuickSettingsButton
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.BoardArrow
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardInteraction
import io.github.nyavotiana23.chessassets.ui.board.BoardUiState
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.EvalBar
import io.github.nyavotiana23.chessassets.ui.board.EvalGraph
import io.github.nyavotiana23.chessassets.ui.board.MoveStrip
import io.github.nyavotiana23.chessassets.ui.board.MoveTable
import io.github.nyavotiana23.chessassets.ui.board.evalLabel
import io.github.nyavotiana23.chessassets.ui.board.moveEvent
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SegmentedControl
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A larger file is refused rather than read into memory. */
private const val MAX_PGN_BYTES = 2_000_000

private enum class TextInput { PGN, FEN }

@Composable
fun AnalysisScreen(
    state: AnalysisUiState,
    board: BoardController,
    onAction: (AnalysisAction) -> Unit,
    exportPgn: () -> String,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onEdit: (fen: String) -> Unit,
    onPlayBot: (fen: String) -> Unit,
    onPlayLocal: (fen: String) -> Unit,
    onSettings: () -> Unit,
    onSend: (pgn: String) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf<TextInput?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buffer = ByteArray(MAX_PGN_BYTES + 1)
                        var size = 0
                        while (size < buffer.size) {
                            val read = stream.read(buffer, size, buffer.size - size)
                            if (read < 0) break
                            size += read
                        }
                        if (size > MAX_PGN_BYTES) null else String(buffer, 0, size)
                    }
                }.getOrNull()
            }
            onAction(if (text == null) AnalysisAction.FileError else AnalysisAction.LoadPgn(text))
        }
    }

    // Leaving for another screen: the engine can only serve one of them.
    fun leave(to: (String) -> Unit) {
        onAction(AnalysisAction.CancelReview)
        to(board.position.fen)
    }

    ScreenScaffold(stringResource(R.string.analysis_title), onBack, actions = { QuickSettingsButton(onSettings) }) {
        BoardLayout(
            Modifier.weight(1f),
            board = { modifier -> EvalBoard(state, board, onAction, modifier) },
            panel = { wide ->
                EngineControls(state, onAction)
                EngineLines(state, board, onAction)
                if (state.preview != null) {
                    SecondaryButton(stringResource(R.string.analysis_back_to_game), { onAction(AnalysisAction.ClosePreview) })
                }
                val marked = bestMoves(state, board)
                if (wide) {
                    MoveTable(board.tree, board.currentId, { onAction(AnalysisAction.Select(it)) }, Modifier.height(240.dp), marked)
                } else {
                    MoveStrip(board.tree, board.currentId, { onAction(AnalysisAction.Select(it)) }, marked = marked)
                }
                Navigation(onAction)
                Variations(board, onAction)
                Review(state, board, onAction)
                Actions(
                    state,
                    board,
                    onAction,
                    onInput = { input = it },
                    onOpenFile = { openFile.launch(arrayOf("application/x-chess-pgn", "application/vnd.chess-pgn", "text/*", "*/*")) },
                    onShare = { context.shareText(exportPgn()) },
                    onSend = { onSend(exportPgn()) },
                    onEdit = { leave(onEdit) },
                    onPlayBot = { leave(onPlayBot) },
                    onPlayLocal = { leave(onPlayLocal) },
                )
            },
        )
        SnackbarHost(snackbar)
    }

    input?.let { kind ->
        TextDialog(
            title = stringResource(if (kind == TextInput.PGN) R.string.analysis_paste_pgn else R.string.analysis_paste_fen),
            onDismiss = { input = null },
        ) { text ->
            input = null
            onAction(if (kind == TextInput.PGN) AnalysisAction.LoadPgn(text) else AnalysisAction.LoadFen(text))
        }
    }
    if (state.chooser.isNotEmpty()) Chooser(state, onAction)
    Sounds(board)
}

@Composable
private fun Sounds(board: BoardController) {
    val feedback = rememberBoardFeedback()
    val settings = LocalAppSettings.current
    val previous = remember { arrayOf<NodeId>(board.currentId) }
    LaunchedEffect(board.currentId) {
        val node = board.node
        val move = node.move
        val parent = node.parent
        if (move != null && parent != null && parent == previous[0]) {
            feedback.play(moveEvent(board.tree.node(parent).position, move, node.position), settings)
        }
        previous[0] = node.id
    }
}

@Composable
private fun EvalBoard(state: AnalysisUiState, board: BoardController, onAction: (AnalysisAction) -> Unit, modifier: Modifier) {
    val settings = LocalAppSettings.current
    val orientation = if (state.flipped) Side.BLACK else Side.WHITE
    val score = state.engine?.lines?.firstOrNull()?.score ?: board.node.eval
    val preview = state.preview
    val shown = if (preview != null) {
        BoardUiState(preview.position, orientation, preview.lastMove, interaction = BoardInteraction.NONE)
    } else {
        board.boardState(orientation, arrows = arrows(state, board), canDrawArrows = true)
    }
    // Sized here: the board cannot answer intrinsic measurements.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val bar = if (state.engineOn || board.node.eval != null) 20.dp else 0.dp
        val side = maxWidth - bar
        Row {
            if (bar > 0.dp) EvalBar(score, Modifier.width(bar).height(side), orientation)
            ChessBoard(shown, BoardAppearance.from(settings), { onAction(AnalysisAction.Board(it)) }, Modifier.size(side))
        }
    }
}

/** Red, blue and purple, after the colour of the settings. */
private val MORE_ARROW_COLORS = longArrayOf(0xCCE0604F, 0xCC7FA7C9, 0xCC9B7FC9)

/** The best move of each line (thinner and lighter for the next ones) and the user's arrows. */
@Composable
private fun arrows(state: AnalysisUiState, board: BoardController): List<BoardArrow> {
    val settings = LocalAppSettings.current.board
    val colors = settings.highlights
    val engine = if (!settings.showEngineArrows) {
        emptyList()
    } else {
        state.engine?.lines.orEmpty().take(3).mapIndexedNotNull { index, line ->
            val move = line.moves.firstOrNull()?.move ?: return@mapIndexedNotNull null
            val color = if (index == 0) colors.engineArrow else (colors.engineArrow and 0x00FFFFFF) or 0x66000000
            BoardArrow(move.from, move.to, color, if (index == 0) 1f else 0.6f)
        }
    }
    return engine + state.arrows.map { (arrow, color) ->
        BoardArrow(arrow.first, arrow.second, if (color == 0) colors.userArrow else MORE_ARROW_COLORS[color - 1])
    }
}

@Composable
private fun EngineControls(state: AnalysisUiState, onAction: (AnalysisAction) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), verticalAlignment = Alignment.CenterVertically) {
        val label = stringResource(R.string.analysis_engine)
        Text(label, style = ChessAssetsType.titleM)
        Switch(
            state.engineOn,
            { onAction(AnalysisAction.Engine(it)) },
            Modifier.padding(start = Spacing.xs).semantics { contentDescription = label },
        )
        state.engine?.let {
            Text(
                stringResource(R.string.analysis_depth, it.depth, it.nps / 1000),
                Modifier.weight(1f).padding(horizontal = Spacing.xs),
                ChessAssetsTheme.colors.textMuted,
                style = ChessAssetsType.label,
            )
        }
    }
    if (state.engineOn) {
        SegmentedControl(
            options = (1..5).toList(),
            selected = state.multiPv,
            label = { "$it" },
            onSelect = { onAction(AnalysisAction.Lines(it)) },
            modifier = Modifier.padding(horizontal = Spacing.m),
        )
        SegmentedControl(
            options = EngineLimit.entries,
            selected = state.limit,
            label = {
                stringResource(
                    when (it) {
                        EngineLimit.INFINITE -> R.string.analysis_limit_infinite
                        EngineLimit.TEN_SECONDS -> R.string.analysis_limit_time
                        EngineLimit.DEPTH_20 -> R.string.analysis_limit_depth
                    },
                )
            },
            onSelect = { onAction(AnalysisAction.Limit(it)) },
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
        )
    }
}

@Composable
private fun EngineLines(state: AnalysisUiState, board: BoardController, onAction: (AnalysisAction) -> Unit) {
    if (!state.engineOn) return
    if (Rules.legalMoves(board.position).isEmpty()) {
        Text(stringResource(R.string.analysis_game_over), Modifier.padding(horizontal = Spacing.m))
        return
    }
    val engine = state.engine
    if (engine == null) {
        Text(
            stringResource(R.string.analysis_thinking),
            Modifier.padding(horizontal = Spacing.m),
            ChessAssetsTheme.colors.textMuted,
        )
        return
    }
    engine.lines.forEachIndexed { line, content ->
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), verticalAlignment = Alignment.CenterVertically) {
            Text(evalLabel(content.score), Modifier.width(56.dp), style = ChessAssetsType.monoMove)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                content.moves.forEachIndexed { index, move ->
                    Text(
                        move.label,
                        Modifier
                            .clickable { onAction(AnalysisAction.PreviewLine(line, index)) }
                            .heightIn(min = Sizes.touchTarget)
                            .padding(horizontal = Spacing.xxs, vertical = Spacing.s),
                        style = ChessAssetsType.monoMove,
                    )
                }
            }
        }
    }
}

@Composable
private fun Navigation(onAction: (AnalysisAction) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        IconButton({ onAction(AnalysisAction.Start) }) { Icon(Icons.Rounded.FirstPage, stringResource(R.string.analysis_first)) }
        IconButton({ onAction(AnalysisAction.Back) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.analysis_previous))
        }
        IconButton({ onAction(AnalysisAction.Forward) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.analysis_next))
        }
        IconButton({ onAction(AnalysisAction.End) }) { Icon(Icons.AutoMirrored.Rounded.LastPage, stringResource(R.string.analysis_last)) }
        IconButton({ onAction(AnalysisAction.Flip) }) { Icon(Icons.Rounded.SwapVert, stringResource(R.string.analysis_flip)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Variations(board: BoardController, onAction: (AnalysisAction) -> Unit) {
    if (board.node.parent == null) return
    val sideLine = board.tree.pathTo(board.currentId).zipWithNext().any { (parent, child) -> parent.children.first() != child.id }
    FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs), Arrangement.spacedBy(Spacing.xs)) {
        if (sideLine) TextButton(stringResource(R.string.analysis_promote), { onAction(AnalysisAction.Promote) })
        TextButton(stringResource(R.string.analysis_delete_from_here), { onAction(AnalysisAction.Delete) })
    }
}

private fun reviewShown(state: AnalysisUiState, board: BoardController): Boolean =
    state.review != null && state.reviewLine == board.tree.mainLine().drop(1).map { it.id }

/** The main line moves that were the engine's own choice. */
private fun bestMoves(state: AnalysisUiState, board: BoardController): Set<NodeId> {
    if (!reviewShown(state, board)) return emptySet()
    return state.review?.plies.orEmpty()
        .filter { it.classification == MoveClassification.BEST }
        .mapNotNull { state.reviewLine.getOrNull(it.ply - 1) }
        .toSet()
}

@Composable
private fun Review(state: AnalysisUiState, board: BoardController, onAction: (AnalysisAction) -> Unit) {
    state.reviewing?.let { (done, total) ->
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.m)) {
            Text(stringResource(R.string.analysis_reviewing, done, total))
            LinearProgressIndicator({ if (total == 0) 0f else done.toFloat() / total }, Modifier.fillMaxWidth())
            TextButton(stringResource(R.string.action_cancel), { onAction(AnalysisAction.CancelReview) })
        }
        return
    }
    val review = state.review?.takeIf { reviewShown(state, board) } ?: return
    val current = state.reviewLine.indexOf(board.currentId)
    EvalGraph(
        review.plies.map { it.eval },
        current.takeIf { it >= 0 },
        { index -> state.reviewLine.getOrNull(index)?.let { onAction(AnalysisAction.Select(it)) } },
        Modifier.padding(horizontal = Spacing.m),
    )
    val ply = review.plies.getOrNull(current)
    if (ply != null && ply.classification != MoveClassification.NONE) {
        val before = board.node.parent?.let { board.tree.node(it).position }
        val best = ply.bestMoveUci?.let(Move::parse)
        val bestSan = if (before != null && best != null && best in Rules.legalMoves(before)) Rules.san(before, best) else null
        val name = stringResource(
            when (ply.classification) {
                MoveClassification.BEST -> R.string.analysis_best_move
                MoveClassification.INACCURACY -> R.string.analysis_inaccuracy
                MoveClassification.MISTAKE -> R.string.analysis_mistake
                else -> R.string.analysis_blunder
            },
        )
        val hint = bestSan?.takeIf { ply.classification != MoveClassification.BEST }
        Text(
            "${ply.classification.symbol} $name" + hint?.let { " · " + stringResource(R.string.analysis_best_was, it) }.orEmpty(),
            Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xxs),
        )
    }
    for (side in Side.entries) {
        val player = state.tags[if (side == Side.WHITE) "White" else "Black"]?.takeIf { it != "?" }
            ?: stringResource(if (side == Side.WHITE) R.string.analysis_white else R.string.analysis_black)
        Text(
            stringResource(
                R.string.analysis_counts,
                player,
                review.count(side, MoveClassification.BEST),
                review.count(side, MoveClassification.INACCURACY),
                review.count(side, MoveClassification.MISTAKE),
                review.count(side, MoveClassification.BLUNDER),
            ),
            Modifier.padding(horizontal = Spacing.m),
            style = ChessAssetsType.label,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(
    state: AnalysisUiState,
    board: BoardController,
    onAction: (AnalysisAction) -> Unit,
    onInput: (TextInput) -> Unit,
    onOpenFile: () -> Unit,
    onShare: () -> Unit,
    onSend: () -> Unit,
    onEdit: () -> Unit,
    onPlayBot: () -> Unit,
    onPlayLocal: () -> Unit,
) {
    val hasMoves = board.tree.root.children.isNotEmpty()
    var menu by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth().padding(Spacing.m), Arrangement.spacedBy(Spacing.xs), Arrangement.spacedBy(Spacing.xs)) {
        SecondaryButton(
            stringResource(R.string.analysis_review),
            { onAction(AnalysisAction.Review) },
            enabled = hasMoves && state.reviewing == null,
        )
        SecondaryButton(stringResource(R.string.analysis_play_bot), onPlayBot)
        SecondaryButton(stringResource(R.string.analysis_play_local), onPlayLocal)
        IconButton({ menu = true }) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more))
            DropdownMenu(menu, { menu = false }) {
                @Composable
                fun item(text: Int, action: () -> Unit) = DropdownMenuItem({ Text(stringResource(text)) }, {
                    menu = false
                    action()
                })
                item(R.string.analysis_paste_pgn) { onInput(TextInput.PGN) }
                item(R.string.analysis_open_file, onOpenFile)
                item(R.string.analysis_paste_fen) { onInput(TextInput.FEN) }
                item(R.string.analysis_edit_position, onEdit)
                item(R.string.analysis_save) { onAction(AnalysisAction.SaveToLibrary) }
                item(R.string.analysis_share, onShare)
                item(R.string.sync_send_to_phone, onSend)
            }
        }
    }
}

@Composable
private fun TextDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3, maxLines = 8)
                TextButton(stringResource(R.string.analysis_from_clipboard), { context.clipboardText()?.let { text = it } })
            }
        },
        confirmButton = { TextButton(stringResource(R.string.action_ok), { onConfirm(text) }, enabled = text.isNotBlank()) },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}

@Composable
private fun Chooser(state: AnalysisUiState, onAction: (AnalysisAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(AnalysisAction.DismissChooser) },
        title = { Text(stringResource(R.string.analysis_choose_game)) },
        text = {
            LazyColumn {
                itemsIndexed(state.chooser) { index, game ->
                    val tags = game.tags
                    Text(
                        "${index + 1}. ${tags["White"] ?: "?"} – ${tags["Black"] ?: "?"}  ${tags["Date"].orEmpty()}",
                        Modifier
                            .fillMaxWidth()
                            .clickable { onAction(AnalysisAction.Choose(index)) }
                            .heightIn(min = Sizes.touchTarget)
                            .padding(vertical = Spacing.s),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(stringResource(R.string.action_cancel), { onAction(AnalysisAction.DismissChooser) }) },
    )
}
