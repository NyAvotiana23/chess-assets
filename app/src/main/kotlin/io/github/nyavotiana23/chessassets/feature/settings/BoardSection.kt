package io.github.nyavotiana23.chessassets.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.BoardSettings
import io.github.nyavotiana23.chessassets.core.model.CoordinatesMode
import io.github.nyavotiana23.chessassets.core.model.HighlightColors
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.BoardArrow
import io.github.nyavotiana23.chessassets.ui.board.BoardInteraction
import io.github.nyavotiana23.chessassets.ui.board.BoardThemes
import io.github.nyavotiana23.chessassets.ui.board.BoardUiState
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.PieceSets
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

/** A position that shows every highlight: a check, a last move, a selected knight and its dots. */
private val SAMPLE: Position =
    requireNotNull(Position.parse("rnbqk1nr/pppp1ppp/8/4p3/1b1PP3/8/PPP2PPP/RNBQKBNR w KQkq - 1 3"))
private val KNIGHT = Square(1, 0)

@Composable
fun SampleBoard(settings: AppSettings, modifier: Modifier = Modifier) {
    val state = remember(settings.board) {
        BoardUiState(
            position = SAMPLE,
            lastMove = Move(Square(5, 7), Square(1, 3)),
            selected = KNIGHT,
            legalMoves = Rules.legalMoves(SAMPLE).filter { it.from == KNIGHT },
            checkSquare = Square(4, 0),
            arrows = if (settings.board.showEngineArrows) {
                listOf(BoardArrow(Square(2, 1), Square(2, 2), settings.board.highlights.engineArrow))
            } else {
                emptyList()
            },
            interaction = BoardInteraction.NONE,
        )
    }
    ChessBoard(state, BoardAppearance.from(settings), {}, modifier)
}

private enum class Highlight(val label: Int, val get: (HighlightColors) -> Long, val set: (HighlightColors, Long) -> HighlightColors) {
    LAST_MOVE(R.string.settings_color_last_move, { it.lastMove }, { h, c -> h.copy(lastMove = c) }),
    SELECTED(R.string.settings_color_selected, { it.selected }, { h, c -> h.copy(selected = c) }),
    CHECK(R.string.settings_color_check, { it.check }, { h, c -> h.copy(check = c) }),
    LEGAL(R.string.settings_color_legal, { it.legalMove }, { h, c -> h.copy(legalMove = c) }),
    PREMOVE(R.string.settings_color_premove, { it.premove }, { h, c -> h.copy(premove = c) }),
    ARROW(R.string.settings_color_arrow, { it.engineArrow }, { h, c -> h.copy(engineArrow = c) }),
    USER_ARROW(R.string.settings_color_user_arrow, { it.userArrow }, { h, c -> h.copy(userArrow = c) }),
}

private enum class CustomSquare { LIGHT, DARK }

private fun ((SettingsAction) -> Unit).board(change: (BoardSettings) -> BoardSettings) =
    this(SettingsAction.Update { it.copy(board = change(it.board)) })

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardThemeChoice(board: BoardSettings, onAction: (SettingsAction) -> Unit) {
    SectionHeader(stringResource(R.string.settings_board_theme))
    FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs), Arrangement.spacedBy(Spacing.xs)) {
        BoardThemes.all.forEach { theme ->
            Swatch(stringResource(theme.nameRes), theme.light, theme.dark, board.themeId == theme.id) {
                onAction.board { it.copy(themeId = theme.id) }
            }
        }
        Swatch(
            stringResource(R.string.board_theme_custom),
            Color(board.customLightSquare),
            Color(board.customDarkSquare),
            board.themeId == BoardSettings.CUSTOM_THEME_ID,
        ) { onAction.board { it.copy(themeId = BoardSettings.CUSTOM_THEME_ID) } }
    }
}

@Composable
fun CoordinatesChoice(board: BoardSettings, onAction: (SettingsAction) -> Unit) {
    SectionHeader(stringResource(R.string.settings_coordinates))
    Choice(CoordinatesMode.entries, board.coordinates, {
        when (it) {
            CoordinatesMode.OFF -> R.string.settings_off
            CoordinatesMode.INSIDE -> R.string.settings_inside
            CoordinatesMode.OUTSIDE -> R.string.settings_outside
        }
    }) { mode -> onAction.board { it.copy(coordinates = mode) } }
}

@Composable
fun LegalMovesToggle(board: BoardSettings, onAction: (SettingsAction) -> Unit) =
    Toggle(R.string.settings_legal_moves, board.showLegalMoves) { on -> onAction.board { it.copy(showLegalMoves = on) } }

/** The piece sets side by side, by their knights; the settings screen shows them in full. */
@Composable
fun PieceSetStrip(board: BoardSettings, onAction: (SettingsAction) -> Unit) {
    val theme = BoardThemes.resolve(board)
    SectionHeader(stringResource(R.string.settings_piece_set))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
        PieceSets.all.forEach { set ->
            val selected = board.pieceSetId == set.id
            Row(
                Modifier
                    .selectable(selected, role = Role.RadioButton) { onAction.board { it.copy(pieceSetId = set.id) } }
                    .semantics { contentDescription = set.id }
                    .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .padding(2.dp),
            ) {
                for ((side, square) in listOf(Side.WHITE to theme.dark, Side.BLACK to theme.light)) {
                    Image(
                        painterResource(set.drawable(Piece(side, PieceType.KNIGHT))),
                        contentDescription = null,
                        modifier = Modifier.background(square).size(Sizes.touchTarget),
                    )
                }
            }
        }
    }
}

@Composable
fun BoardOptions(settings: AppSettings, onAction: (SettingsAction) -> Unit) {
    val board = settings.board
    fun change(transform: (BoardSettings) -> BoardSettings) = onAction.board(transform)
    var square by rememberSaveable { mutableStateOf<CustomSquare?>(null) }
    var highlight by rememberSaveable { mutableStateOf<Highlight?>(null) }

    BoardThemeChoice(board, onAction)
    if (board.themeId == BoardSettings.CUSTOM_THEME_ID) {
        ColorRow(stringResource(R.string.settings_light_squares), board.customLightSquare) { square = CustomSquare.LIGHT }
        ColorRow(stringResource(R.string.settings_dark_squares), board.customDarkSquare) { square = CustomSquare.DARK }
        if (BoardThemes.tooSimilar(Color(board.customLightSquare), Color(board.customDarkSquare))) {
            Text(
                stringResource(R.string.settings_contrast_warning),
                Modifier.padding(Spacing.m),
                ChessAssetsTheme.colors.warning,
            )
        }
    }

    SectionHeader(stringResource(R.string.settings_piece_set))
    val theme = BoardThemes.resolve(board)
    PieceSets.all.forEach { set ->
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Sizes.touchTarget)
                .selectable(board.pieceSetId == set.id, role = Role.RadioButton) { change { it.copy(pieceSetId = set.id) } }
                .background(if (board.pieceSetId == set.id) ChessAssetsTheme.colors.surfaceRaised else Color.Transparent)
                .padding(horizontal = Spacing.m, vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(set.id, Modifier.weight(1f))
            listOf(PieceType.KING, PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN)
                .forEachIndexed { index, type ->
                    val piece = Piece(if (index % 2 == 0) Side.WHITE else Side.BLACK, type)
                    Image(
                        painterResource(set.drawable(piece)),
                        contentDescription = null,
                        modifier = Modifier.background(if (index % 2 == 0) theme.dark else theme.light).size(32.dp),
                    )
                }
        }
    }

    CoordinatesChoice(board, onAction)
    LegalMovesToggle(board, onAction)
    Toggle(R.string.settings_engine_arrows, board.showEngineArrows) { on -> change { it.copy(showEngineArrows = on) } }

    SectionHeader(stringResource(R.string.settings_highlights))
    Highlight.entries.forEach { entry ->
        ColorRow(stringResource(entry.label), entry.get(board.highlights)) { highlight = entry }
    }
    ActionRow(R.string.settings_reset_colors) { change { it.copy(highlights = HighlightColors()) } }

    square?.let { edited ->
        val light = edited == CustomSquare.LIGHT
        ColorPickerDialog(
            stringResource(if (light) R.string.settings_light_squares else R.string.settings_dark_squares),
            if (light) board.customLightSquare else board.customDarkSquare,
            { color ->
                change { if (light) it.copy(customLightSquare = color) else it.copy(customDarkSquare = color) }
                square = null
            },
            { square = null },
        )
    }
    highlight?.let { edited ->
        ColorPickerDialog(
            stringResource(edited.label),
            edited.get(board.highlights),
            { color ->
                change { it.copy(highlights = edited.set(it.highlights, color)) }
                highlight = null
            },
            { highlight = null },
        )
    }
}

@Composable
private fun Swatch(name: String, light: Color, dark: Color, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent).padding(2.dp),
        ) {
            Box(Modifier.background(light).size(28.dp, Sizes.touchTarget))
            Box(Modifier.background(dark).size(28.dp, Sizes.touchTarget))
        }
        Text(name)
    }
}

@Composable
private fun ColorRow(label: String, color: Long, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touchTarget)
            .selectable(false, role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Text(hexOf(color), Modifier.padding(end = Spacing.xs), ChessAssetsTheme.colors.textMuted)
        Box(Modifier.size(32.dp).background(Color(color)).border(1.dp, ChessAssetsTheme.colors.outline))
    }
}
