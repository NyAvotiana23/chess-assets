@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.BoardSettings
import io.github.nyavotiana23.chessassets.core.model.Side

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
    val legalMoves: List<Move> = emptyList(),
    val checkSquare: Square? = null,
    val premove: Move? = null,
    val arrows: List<BoardArrow> = emptyList(),
    /** Table mode: draw the pieces of this side upside down. */
    val rotatedSide: Side? = null,
    val interaction: BoardInteraction = BoardInteraction.SIDE_TO_MOVE,
)

/** Board colours, piece set, coordinates and highlights, all from the user settings. */
@Immutable
data class BoardAppearance(val board: BoardSettings, val animationMillis: Int) {
    companion object {
        fun from(settings: AppSettings) = BoardAppearance(settings.board, settings.gameplay.animationSpeed.millis)
    }
}

/** What the user did on the board. The screen decides what it means. */
sealed interface BoardIntent {
    /** A drag or a tap-tap; [move] has no promotion piece unless the board asked for one. */
    data class MovePiece(val move: Move) : BoardIntent

    data class Tap(val square: Square) : BoardIntent

    /** Long press and drag (analysis). */
    data class DrawArrow(val from: Square, val to: Square) : BoardIntent
}

/** The one board of the app (ARCHITECTURE §6.3). */
@Composable
fun ChessBoard(state: BoardUiState, appearance: BoardAppearance, onIntent: (BoardIntent) -> Unit, modifier: Modifier = Modifier) {
    // Implemented in a later wave.
    Box(modifier.aspectRatio(1f))
}
