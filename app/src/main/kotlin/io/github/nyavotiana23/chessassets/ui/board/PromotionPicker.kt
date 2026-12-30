package io.github.nyavotiana23.chessassets.ui.board

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.roundToInt

/** The localised name of a piece, "white pawn". */
@Composable
fun pieceName(piece: Piece): String = stringResource(
    when (piece.side) {
        Side.WHITE -> when (piece.type) {
            PieceType.PAWN -> R.string.board_piece_white_pawn
            PieceType.KNIGHT -> R.string.board_piece_white_knight
            PieceType.BISHOP -> R.string.board_piece_white_bishop
            PieceType.ROOK -> R.string.board_piece_white_rook
            PieceType.QUEEN -> R.string.board_piece_white_queen
            PieceType.KING -> R.string.board_piece_white_king
        }
        Side.BLACK -> when (piece.type) {
            PieceType.PAWN -> R.string.board_piece_black_pawn
            PieceType.KNIGHT -> R.string.board_piece_black_knight
            PieceType.BISHOP -> R.string.board_piece_black_bishop
            PieceType.ROOK -> R.string.board_piece_black_rook
            PieceType.QUEEN -> R.string.board_piece_black_queen
            PieceType.KING -> R.string.board_piece_black_king
        }
    },
)

/** Vertical picker over the promotion file, queen first. [onPick] receives null when dismissed. */
@Composable
internal fun PromotionPicker(
    geometry: BoardGeometry,
    target: Square,
    side: Side,
    painters: Map<Piece, Painter>,
    upsideDown: Boolean,
    onPick: (PieceType?) -> Unit,
) {
    BackHandler { onPick(null) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable { onPick(null) })
    val choices = listOf(PieceType.QUEEN, PieceType.KNIGHT, PieceType.ROOK, PieceType.BISHOP)
    val downward = geometry.row(target) == 0
    val x = geometry.margin + geometry.column(target) * geometry.square
    val y = geometry.margin + (if (downward) 0f else 4 * geometry.square)
    val cell = with(LocalDensity.current) { geometry.square.toDp() }
    Column(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        for (type in if (downward) choices else choices.reversed()) {
            val piece = Piece(side, type)
            Image(
                painters.getValue(piece),
                contentDescription = stringResource(R.string.board_promote_to, pieceName(piece)),
                modifier = Modifier.size(cell).clickable { onPick(type) }.rotate(if (upsideDown) 180f else 0f),
            )
        }
    }
}
