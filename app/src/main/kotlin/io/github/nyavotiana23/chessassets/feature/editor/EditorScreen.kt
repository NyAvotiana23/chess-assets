package io.github.nyavotiana23.chessassets.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.ValidationError
import io.github.nyavotiana23.chessassets.core.model.CoordinatesMode
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.analysis.BoardLayout
import io.github.nyavotiana23.chessassets.feature.analysis.clipboardText
import io.github.nyavotiana23.chessassets.feature.analysis.copyText
import io.github.nyavotiana23.chessassets.feature.settings.QuickSettingsButton
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.BoardGeometry
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.BoardInteraction
import io.github.nyavotiana23.chessassets.ui.board.BoardThemes
import io.github.nyavotiana23.chessassets.ui.board.BoardUiState
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.PieceSets
import io.github.nyavotiana23.chessassets.ui.board.pieceName
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.InputField
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SegmentedControl
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import kotlin.math.floor
import kotlin.math.roundToInt

/** A palette piece being dragged; [at] is in root coordinates. */
private data class Carried(val piece: Piece, val at: Offset)

@Composable
fun EditorScreen(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onAnalyse: (fen: String) -> Unit,
    onPlayBot: (fen: String) -> Unit,
    onPlayLocal: (fen: String) -> Unit,
    onSettings: () -> Unit,
) {
    var carried by remember { mutableStateOf<Carried?>(null) }
    var boardBounds by remember { mutableStateOf(Rect.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val outside = LocalAppSettings.current.board.coordinates == CoordinatesMode.OUTSIDE
    val orientation = if (state.flipped) Side.BLACK else Side.WHITE

    fun drop() {
        val piece = carried ?: return
        carried = null
        // The same grid as ChessBoard's: a margin for outside coordinates, squares of whole pixels.
        val margin = if (outside) floor(boardBounds.width * 0.04f) else 0f
        val geometry = BoardGeometry(floor((boardBounds.width - 2 * margin) / 8), margin, orientation)
        geometry.squareAt(piece.at - boardBounds.topLeft)?.let { onAction(EditorAction.Place(piece.piece, it)) }
    }

    Box(Modifier.onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        ScreenScaffold(stringResource(R.string.editor_title), onBack, actions = { QuickSettingsButton(onSettings) }) {
            BoardLayout(
                Modifier.weight(1f),
                board = { modifier ->
                    Board(state, onAction, modifier.fillMaxWidth().onGloballyPositioned { boardBounds = it.boundsInRoot() })
                },
                panel = { _ ->
                    Errors(state)
                    for (side in Side.entries) {
                        Palette(side, state.tool, onAction, { carried = it }, ::drop)
                    }
                    Options(state, onAction)
                    FenField(state, onAction)
                    Actions(state, onAction, onAnalyse, onPlayBot, onPlayLocal)
                },
            )
            SnackbarHost(snackbar)
        }
        carried?.let { piece ->
            val size = Sizes.touchTarget
            val half = with(LocalDensity.current) { size.toPx() / 2 }
            Image(
                painterResource(PieceSets.byId(LocalAppSettings.current.board.pieceSetId).drawable(piece.piece)),
                null,
                Modifier
                    .offset {
                        val at = piece.at - rootOrigin
                        IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt())
                    }
                    .size(size),
            )
        }
    }
}

@Composable
private fun Board(state: EditorUiState, onAction: (EditorAction) -> Unit, modifier: Modifier) {
    ChessBoard(
        BoardUiState(
            position = state.position,
            orientation = if (state.flipped) Side.BLACK else Side.WHITE,
            interaction = BoardInteraction.FREE,
        ),
        BoardAppearance.from(LocalAppSettings.current),
        { intent ->
            when (intent) {
                is BoardIntent.Tap -> onAction(EditorAction.Tap(intent.square))
                is BoardIntent.MovePiece -> onAction(EditorAction.MovePiece(intent.move.from, intent.move.to))
                is BoardIntent.DropOff -> onAction(EditorAction.Remove(intent.square))
                is BoardIntent.DrawArrow -> Unit
            }
        },
        modifier,
    )
}

@Composable
private fun errorText(error: ValidationError): String {
    @Composable
    fun side(side: Side) = stringResource(if (side == Side.WHITE) R.string.editor_white else R.string.editor_black)
    return when (error) {
        is ValidationError.MissingKing -> stringResource(R.string.editor_error_missing_king, side(error.side))
        is ValidationError.TooManyKings -> stringResource(R.string.editor_error_too_many_kings, side(error.side), error.count)
        is ValidationError.PawnOnBackRank -> stringResource(R.string.editor_error_pawn_rank, error.square.name)
        is ValidationError.OpponentInCheck -> stringResource(R.string.editor_error_in_check, side(error.side))
        is ValidationError.InvalidCastlingRight -> stringResource(
            R.string.editor_error_castling,
            side(error.side),
            if (error.kingSide) "O-O" else "O-O-O",
        )
        is ValidationError.InvalidEnPassant -> stringResource(R.string.editor_error_en_passant, error.square.name)
        is ValidationError.TooManyPieces -> stringResource(R.string.editor_error_too_many_pieces, side(error.side))
    }
}

@Composable
private fun Errors(state: EditorUiState) {
    Column(Modifier.padding(horizontal = Spacing.m)) {
        if (state.enPassantUnreadable) {
            Text(stringResource(R.string.editor_error_en_passant, state.enPassant), color = ChessAssetsTheme.colors.danger)
        }
        state.errors.forEach { Text(errorText(it), color = ChessAssetsTheme.colors.danger) }
    }
}

@Composable
private fun Palette(side: Side, tool: EditorTool?, onAction: (EditorAction) -> Unit, onCarry: (Carried) -> Unit, onDrop: () -> Unit) {
    val board = LocalAppSettings.current.board
    val pieceSet = PieceSets.byId(board.pieceSetId)
    // Pieces need a square under them: black ones vanish on a dark background.
    val square = BoardThemes.resolve(board).let { if (side == Side.WHITE) it.dark else it.light }
    Row(Modifier.fillMaxWidth(), Arrangement.Center) {
        PieceType.entries.forEach { type ->
            val piece = Piece(side, type)
            val name = pieceName(piece)
            PaletteItem(name, tool == EditorTool.Place(piece), { onAction(EditorAction.SelectTool(EditorTool.Place(piece))) }) {
                Image(
                    painterResource(pieceSet.drawable(piece)),
                    null,
                    Modifier
                        .size(Sizes.touchTarget)
                        .background(square, MaterialTheme.shapes.small)
                        .draggable(piece, onCarry, onDrop),
                )
            }
        }
        val eraser = stringResource(R.string.editor_eraser)
        PaletteItem(eraser, tool == EditorTool.Eraser, { onAction(EditorAction.SelectTool(EditorTool.Eraser)) }) {
            Icon(Icons.Rounded.DeleteOutline, null, Modifier.padding(Spacing.s))
        }
    }
}

@Composable
private fun PaletteItem(name: String, isSelected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val color = if (isSelected) MaterialTheme.colorScheme.primary else ChessAssetsTheme.colors.outline
    Box(
        Modifier
            .size(Sizes.touchTarget)
            .border(if (isSelected) Spacing.xxs / 2 else Spacing.xxs / 8, color, MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = name
                selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Reports the finger position in root coordinates while [piece] is dragged out of the palette. */
@Composable
private fun Modifier.draggable(piece: Piece, onCarry: (Carried) -> Unit, onDrop: () -> Unit): Modifier {
    var origin by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val carry by rememberUpdatedState(onCarry)
    val drop by rememberUpdatedState(onDrop)
    return onGloballyPositioned { origin = it }.pointerInput(piece) {
        var at = Offset.Zero
        detectDragGestures(
            onDragStart = { start -> at = (origin?.positionInRoot() ?: Offset.Zero) + start },
            onDragEnd = { drop() },
            onDragCancel = { drop() },
        ) { change, amount ->
            change.consume()
            at += amount
            carry(Carried(piece, at))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Options(state: EditorUiState, onAction: (EditorAction) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        FlowRow(Modifier.padding(top = Spacing.xs), Arrangement.spacedBy(Spacing.xs), Arrangement.spacedBy(Spacing.xs)) {
            SecondaryButton(stringResource(R.string.editor_clear), { onAction(EditorAction.Clear) })
            SecondaryButton(stringResource(R.string.editor_initial), { onAction(EditorAction.Initial) })
            SecondaryButton(stringResource(R.string.editor_flip), { onAction(EditorAction.Flip) })
        }
        SegmentedControl(
            options = Side.entries,
            selected = state.sideToMove,
            label = { stringResource(if (it == Side.WHITE) R.string.editor_white_to_move else R.string.editor_black_to_move) },
            onSelect = { onAction(EditorAction.SideToMove(it)) },
        )
        val rights = state.castling
        CastlingRow(Side.WHITE, rights.whiteKingSide, rights.whiteQueenSide, onAction)
        CastlingRow(Side.BLACK, rights.blackKingSide, rights.blackQueenSide, onAction)
        InputField(state.enPassant, { onAction(EditorAction.EnPassant(it)) }, stringResource(R.string.editor_en_passant))
    }
}

@Composable
private fun CastlingRow(side: Side, kingSide: Boolean, queenSide: Boolean, onAction: (EditorAction) -> Unit) {
    val name = stringResource(if (side == Side.WHITE) R.string.editor_white else R.string.editor_black)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        for ((king, checked) in listOf(true to kingSide, false to queenSide)) {
            val label = if (king) "O-O" else "O-O-O"
            Checkbox(
                checked,
                { onAction(EditorAction.Castling(side, king, it)) },
                Modifier.semantics { contentDescription = "$name $label" },
            )
            Text(label)
        }
    }
}

@Composable
private fun FenField(state: EditorUiState, onAction: (EditorAction) -> Unit) {
    val context = LocalContext.current
    // Follows the board; typing is applied as soon as it reads as a FEN.
    var text by remember(state.position.fen) { mutableStateOf(state.position.fen) }
    Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs)) {
        OutlinedTextField(
            text,
            { text = it },
            Modifier.fillMaxWidth(),
            label = { Text("FEN") },
            isError = state.fenError,
            supportingText = if (state.fenError) {
                { Text(stringResource(R.string.editor_fen_invalid)) }
            } else {
                null
            },
        )
        Row {
            TextButton(stringResource(R.string.editor_apply), { onAction(EditorAction.SetFen(text)) })
            TextButton(stringResource(R.string.editor_copy), { context.copyText(state.position.fen) })
            TextButton(stringResource(R.string.editor_paste), {
                context.clipboardText()?.let { onAction(EditorAction.SetFen(it.trim())) }
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    onAnalyse: (String) -> Unit,
    onPlayBot: (String) -> Unit,
    onPlayLocal: (String) -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    val fen = state.position.fen
    FlowRow(Modifier.fillMaxWidth().padding(Spacing.m), Arrangement.spacedBy(Spacing.xs), Arrangement.spacedBy(Spacing.xs)) {
        PrimaryButton(stringResource(R.string.editor_analyse), { onAnalyse(fen) }, enabled = state.valid)
        SecondaryButton(stringResource(R.string.editor_play_bot), { onPlayBot(fen) }, enabled = state.valid)
        SecondaryButton(stringResource(R.string.editor_play_local), { onPlayLocal(fen) }, enabled = state.valid)
        SecondaryButton(stringResource(R.string.editor_favourite), { naming = true }, enabled = state.valid)
    }
    if (naming) {
        var label by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text(stringResource(R.string.editor_favourite)) },
            text = {
                OutlinedTextField(label, { label = it }, label = { Text(stringResource(R.string.editor_name)) }, singleLine = true)
            },
            confirmButton = {
                TextButton(stringResource(R.string.action_save), {
                    naming = false
                    onAction(EditorAction.SaveFavourite(label))
                }, enabled = label.isNotBlank())
            },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), { naming = false }) },
        )
    }
}
