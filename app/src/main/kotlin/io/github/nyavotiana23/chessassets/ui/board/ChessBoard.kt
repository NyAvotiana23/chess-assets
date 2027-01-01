package io.github.nyavotiana23.chessassets.ui.board

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.BoardSettings
import io.github.nyavotiana23.chessassets.core.model.CoordinatesMode
import io.github.nyavotiana23.chessassets.core.model.MoveInput
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.floor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SNAP_BACK_MILLIS = 150
private const val FLIP_MILLIS = 300
private const val OUTSIDE_MARGIN = 0.04f

/** An arrow, or a circle when [from] equals [to]. */
data class BoardArrow(val from: Square, val to: Square, val color: Long, val width: Float = 1f)

/** Who may move pieces on the board. */
enum class BoardInteraction { NONE, SIDE_TO_MOVE, WHITE, BLACK, FREE }

@Immutable
data class BoardUiState(
    val position: Position = Position.START,
    /** The side drawn at the bottom. */
    val orientation: Side = Side.WHITE,
    val lastMove: Move? = null,
    val selected: Square? = null,
    /** Legal moves of the [selected] piece, drawn as dots. */
    val legalMoves: List<Move> = emptyList(),
    val checkSquare: Square? = null,
    val premove: Move? = null,
    val arrows: List<BoardArrow> = emptyList(),
    /** Table mode: draw the pieces of this side upside down. */
    val rotatedSide: Side? = null,
    val interaction: BoardInteraction = BoardInteraction.SIDE_TO_MOVE,
    /** Long press (and drag) emits [BoardIntent.DrawArrow]. */
    val canDrawArrows: Boolean = false,
)

/** Board colours, piece set, coordinates, highlights and input preferences, all from the user settings. */
@Immutable
data class BoardAppearance(
    val board: BoardSettings,
    val animationMillis: Int,
    val moveInput: MoveInput = MoveInput.BOTH,
    val autoQueen: Boolean = false,
    val vibration: Boolean = true,
) {
    companion object {
        fun from(settings: AppSettings) = BoardAppearance(
            settings.board,
            settings.gameplay.animationSpeed.millis,
            settings.gameplay.moveInput,
            settings.gameplay.autoQueen,
            settings.sound.vibration,
        )
    }
}

/** What the user did on the board. The screen decides what it means. */
sealed interface BoardIntent {
    /** A drag or a tap-tap; [move] has no promotion piece unless the board asked for one. */
    data class MovePiece(val move: Move) : BoardIntent

    data class Tap(val square: Square) : BoardIntent

    /** Long press and drag (analysis). */
    data class DrawArrow(val from: Square, val to: Square) : BoardIntent

    /** A piece dragged out of a [BoardInteraction.FREE] board (position editor). */
    data class DropOff(val square: Square) : BoardIntent
}

private data class Drag(val from: Square, val finger: Offset)

/** The one board of the app (ARCHITECTURE §6.3). Square, and as large as the space it is given. */
@Composable
fun ChessBoard(state: BoardUiState, appearance: BoardAppearance, onIntent: (BoardIntent) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        val available = minOf(constraints.maxWidth, constraints.maxHeight).toFloat()
        val outside = appearance.board.coordinates == CoordinatesMode.OUTSIDE
        val margin = if (outside) floor(available * OUTSIDE_MARGIN) else 0f
        // A multiple of 8 px keeps the squares crisp.
        val squarePx = floor((available - 2 * margin) / 8)
        if (squarePx <= 0f) return@BoxWithConstraints
        val side = with(LocalDensity.current) { (squarePx * 8 + 2 * margin).toDp() }

        val pieceSet = PieceSets.byId(appearance.board.pieceSetId)
        val painters = piecePainters(pieceSet)
        val rotation = remember { Animatable(0f) }
        val orientation = shownOrientation(state.orientation, appearance.animationMillis, rotation)
        val geometry = BoardGeometry(squarePx, margin, orientation)

        // Piece movement: compare with the position shown before. A dragged piece is already on its square.
        val previous = remember { arrayOf(state.position) }
        var dropped by remember { mutableStateOf<Move?>(null) }
        val transition = remember(state.position) {
            val all = transition(previous[0], state.position)
            val skipped = dropped
            previous[0] = state.position
            all.copy(motions = all.motions.filterNot { it.from == skipped?.from && it.to == skipped?.to })
        }
        val progress = remember(state.position) { Animatable(0f) }
        LaunchedEffect(progress) {
            dropped = null
            progress.animateTo(1f, tween(appearance.animationMillis, easing = LinearOutSlowInEasing))
        }

        var drag by remember { mutableStateOf<Drag?>(null) }
        // The move waiting for its piece, valid only in the position it was asked in.
        var promotion by remember { mutableStateOf<Pair<Position, Move>?>(null) }
        val snapBack = remember { Animatable(1f) }
        var snapping by remember { mutableStateOf<Drag?>(null) }
        val scope = rememberCoroutineScope()
        val view = LocalView.current

        val latest by rememberUpdatedState(state)
        val look by rememberUpdatedState(appearance)
        val send by rememberUpdatedState(onIntent)

        fun requestMove(from: Square, to: Square) {
            val piece = latest.position.pieceAt(from) ?: return
            val promotes = latest.interaction != BoardInteraction.FREE && isPromotion(piece, to)
            when {
                !promotes -> send(BoardIntent.MovePiece(Move(from, to)))
                look.autoQueen -> send(BoardIntent.MovePiece(Move(from, to, PieceType.QUEEN)))
                else -> promotion = latest.position to Move(from, to)
            }
        }

        fun tap(square: Square) {
            // Under drag-only input a tap never moves.
            val selected = latest.selected.takeIf { look.moveInput != MoveInput.DRAG && it != square }
            if (selected != null && canTarget(latest, selected, square)) {
                requestMove(selected, square)
            } else {
                send(BoardIntent.Tap(square))
            }
        }

        fun slideBack(from: Square, origin: Offset) {
            if (look.vibration) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            scope.launch {
                snapping = Drag(from, origin)
                snapBack.snapTo(0f)
                snapBack.animateTo(1f, tween(if (look.animationMillis > 0) SNAP_BACK_MILLIS else 0))
                snapping = null
            }
        }

        fun drop(from: Square, point: Offset) {
            val to = geometry.squareAt(point)
            when {
                to == from -> Unit
                to == null && latest.interaction == BoardInteraction.FREE -> send(BoardIntent.DropOff(from))
                to != null && canTarget(latest, from, to) -> {
                    dropped = Move(from, to)
                    requestMove(from, to)
                }
                else -> slideBack(from, point)
            }
        }

        val input = Modifier.pointerInput(geometry) {
            boardGestures(
                geometry,
                state = { latest },
                input = { look.moveInput },
                onTap = ::tap,
                onArrow = { from, to -> send(BoardIntent.DrawArrow(from, to)) },
                onDragStart = { if (latest.selected != it) send(BoardIntent.Tap(it)) },
                onDrag = { from, finger -> drag = Drag(from, finger) },
                onDrop = { from, point ->
                    drag = null
                    drop(from, point)
                },
            )
        }

        Box(Modifier.size(side)) {
            BoardCanvas(
                state,
                appearance,
                geometry,
                painters,
                transition,
                progress = { progress.value },
                drag = drag,
                returning = snapping,
                returnProgress = { snapBack.value },
                modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation.value }.then(input),
            )
            SquareSemantics(state, geometry, ::tap)
            MoveAnnouncement(state, transition.fading.values.firstOrNull())
            promotion?.takeIf { it.first == state.position }?.second?.let { pending ->
                val piece = state.position.pieceAt(pending.from) ?: return@let
                PromotionPicker(geometry, pending.to, piece.side, painters, state.rotatedSide == piece.side) { type ->
                    promotion = null
                    if (type != null) send(BoardIntent.MovePiece(pending.copy(promotion = type))) else dropped = null
                }
            }
        }
    }
}

@Composable
private fun BoardCanvas(
    state: BoardUiState,
    appearance: BoardAppearance,
    geometry: BoardGeometry,
    painters: Map<Piece, Painter>,
    transition: Transition,
    progress: () -> Float,
    drag: Drag?,
    returning: Drag?,
    returnProgress: () -> Float,
    modifier: Modifier,
) {
    val theme = BoardThemes.resolve(appearance.board)
    val textures = (theme as? BoardTheme.Texture)?.let {
        ImageBitmap.imageResource(it.lightRes) to ImageBitmap.imageResource(it.darkRes)
    }
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        drawSquares(geometry, theme, textures)
        drawHighlights(geometry, state, appearance.board.highlights, appearance.board.showLegalMoves)
        drawCoordinates(geometry, appearance.board.coordinates, theme, measurer)
        drag?.let { d -> geometry.squareAt(d.finger)?.let { drawTarget(geometry, it) } }

        val pieces = PieceLayer(geometry, painters, state.rotatedSide)
        drawPieces(pieces, state.position, transition, progress(), hidden = drag?.from ?: returning?.from)
        drawArrows(geometry, state.arrows)
        returning?.let { drawReturning(pieces, state.position, it.from, it.finger, returnProgress()) }
        drag?.let { drawLifted(pieces, state.position, it.from, it.finger) }
    }
}

@Composable
private fun piecePainters(set: PieceSet): Map<Piece, Painter> = buildMap {
    Side.entries.forEach { side ->
        PieceType.entries.forEach { type ->
            val piece = Piece(side, type)
            put(piece, painterResource(set.drawable(piece)))
        }
    }
}

/** The orientation to draw: a change waits for the move to finish, then the board turns. */
@Composable
private fun shownOrientation(wanted: Side, moveMillis: Int, rotation: Animatable<Float, AnimationVector1D>): Side {
    var orientation by remember { mutableStateOf(wanted) }
    LaunchedEffect(wanted) {
        // A flip interrupted by another one must not leave the board tilted.
        rotation.snapTo(0f)
        if (orientation != wanted) {
            delay(moveMillis.toLong())
            orientation = wanted
            if (moveMillis > 0) {
                rotation.snapTo(180f)
                rotation.animateTo(0f, tween(FLIP_MILLIS, easing = FastOutSlowInEasing))
            }
        }
    }
    return orientation
}

/** Says the last move in words to a screen reader (DESIGN §9): "white knight, g1 to f3, check". */
@Composable
private fun MoveAnnouncement(state: BoardUiState, captured: Piece?) {
    val move = state.lastMove ?: return
    val piece = state.position.pieceAt(move.to) ?: return
    val words = listOfNotNull(
        stringResource(R.string.board_move, pieceName(piece), move.from.name, move.to.name),
        captured?.let { stringResource(R.string.board_move_takes, pieceName(it)) },
        state.checkSquare?.let { stringResource(R.string.board_move_check) },
    ).joinToString(", ")
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = words
        },
    )
}

/** One node per square for TalkBack: "e4, white pawn". */
@Composable
private fun SquareSemantics(state: BoardUiState, geometry: BoardGeometry, onTap: (Square) -> Unit) {
    val density = LocalDensity.current
    val cell = with(density) { geometry.square.toDp() }
    Column(Modifier.padding(with(density) { geometry.margin.toDp() })) {
        for (row in 0..7) {
            Row {
                for (column in 0..7) {
                    val square = geometry.squareOf(column, row)
                    val piece = state.position.pieceAt(square)
                    val label = if (piece == null) {
                        stringResource(R.string.board_square_empty, square.name)
                    } else {
                        stringResource(R.string.board_square_piece, square.name, pieceName(piece))
                    }
                    Box(
                        Modifier.size(cell).semantics {
                            contentDescription = label
                            selected = state.selected == square
                            onClick {
                                onTap(square)
                                true
                            }
                        },
                    )
                }
            }
        }
    }
}
