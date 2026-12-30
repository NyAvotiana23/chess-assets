package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.CoordinatesMode
import io.github.nyavotiana23.chessassets.core.model.HighlightColors
import io.github.nyavotiana23.chessassets.core.model.Side
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal fun DrawScope.drawSquares(geometry: BoardGeometry, theme: BoardTheme, textures: Pair<ImageBitmap, ImageBitmap>?) {
    val size = Size(geometry.square, geometry.square)
    for (square in Square.all) {
        val light = (square.file + square.rank) % 2 == 1
        val at = geometry.topLeft(square)
        if (textures == null) {
            drawRect(if (light) theme.light else theme.dark, at, size)
        } else {
            // Each square shows its own part of the tile, so no two neighbours look stamped.
            val image = if (light) textures.first else textures.second
            val tile = IntSize(image.width / 8, image.height / 8)
            drawImage(
                image,
                srcOffset = IntOffset(square.file * tile.width, square.rank * tile.height),
                srcSize = tile,
                dstOffset = IntOffset(at.x.toInt(), at.y.toInt()),
                dstSize = IntSize(geometry.square.toInt(), geometry.square.toInt()),
            )
        }
    }
}

internal fun DrawScope.drawHighlights(geometry: BoardGeometry, state: BoardUiState, colors: HighlightColors, showLegalMoves: Boolean) {
    val size = Size(geometry.square, geometry.square)
    fun fill(square: Square, color: Long) = drawRect(Color(color), geometry.topLeft(square), size)
    state.lastMove?.let {
        fill(it.from, colors.lastMove)
        fill(it.to, colors.lastMove)
    }
    state.premove?.let {
        fill(it.from, colors.premove)
        fill(it.to, colors.premove)
    }
    state.selected?.let { fill(it, colors.selected) }
    state.checkSquare?.let { square ->
        val center = geometry.center(square)
        val color = Color(colors.check)
        drawRect(
            Brush.radialGradient(listOf(color, color.copy(alpha = 0.6f), Color.Transparent), center, geometry.square * 0.6f),
            geometry.topLeft(square),
            size,
        )
    }
    if (!showLegalMoves) return
    for (square in state.legalMoves.map { it.to }.distinct()) {
        val color = Color(colors.legalMove)
        if (state.position.pieceAt(square) == null) {
            drawCircle(color, geometry.square * 0.14f, geometry.center(square))
        } else {
            val width = geometry.square * 0.08f
            drawCircle(color, (geometry.square - width) / 2, geometry.center(square), style = Stroke(width))
        }
    }
}

/** The square under a dragged piece. */
internal fun DrawScope.drawTarget(geometry: BoardGeometry, square: Square) {
    val width = geometry.square * 0.08f
    drawRect(
        Color.White.copy(alpha = 0.7f),
        geometry.topLeft(square) + Offset(width / 2, width / 2),
        Size(geometry.square - width, geometry.square - width),
        style = Stroke(width),
    )
}

internal fun DrawScope.drawCoordinates(geometry: BoardGeometry, mode: CoordinatesMode, theme: BoardTheme, measurer: TextMeasurer) {
    if (mode == CoordinatesMode.OFF) return
    val inside = mode == CoordinatesMode.INSIDE
    val textSize = (if (inside) geometry.square * 0.2f else geometry.margin * 0.7f).toSp()
    fun write(text: String, at: Offset, color: Color, anchorX: Float, anchorY: Float) {
        val layout = measurer.measure(text, TextStyle(color = color, fontSize = textSize, fontWeight = FontWeight.SemiBold))
        drawText(layout, topLeft = at - Offset(layout.size.width * anchorX, layout.size.height * anchorY))
    }
    for (i in 0..7) {
        val bottom = geometry.squareOf(i, 7)
        val left = geometry.squareOf(0, i)
        val file = bottom.name.take(1)
        val rank = left.name.drop(1)
        if (inside) {
            // The colour of the opposite square, in the corner of the edge squares.
            val fileColor = if ((bottom.file + bottom.rank) % 2 == 1) theme.dark else theme.light
            val rankColor = if ((left.file + left.rank) % 2 == 1) theme.dark else theme.light
            val pad = geometry.square * 0.05f
            write(file, geometry.topLeft(bottom) + Offset(geometry.square - pad, geometry.square), fileColor, 1f, 1f)
            write(rank, geometry.topLeft(left) + Offset(pad, 0f), rankColor, 0f, 0f)
        } else {
            // Mid grey reads on both the light and the dark app background.
            val color = Color(0xFF8A8A8A)
            val middle = geometry.margin + (i + 0.5f) * geometry.square
            write(file, Offset(middle, geometry.margin * 1.5f + 8 * geometry.square), color, 0.5f, 0.5f)
            write(rank, Offset(geometry.margin / 2, middle), color, 0.5f, 0.5f)
        }
    }
}

/** What is needed to draw any piece of the board. */
internal class PieceLayer(val geometry: BoardGeometry, private val painters: Map<Piece, Painter>, private val rotatedSide: Side?) {
    fun upsideDown(piece: Piece): Boolean = piece.side == rotatedSide

    fun DrawScope.draw(piece: Piece, topLeft: Offset, size: Float = geometry.square, alpha: Float = 1f) =
        drawPiece(painters.getValue(piece), topLeft, size, upsideDown(piece), alpha)
}

/** The pieces of [position], those of [transition] on their way; [hidden] is being dragged. */
internal fun DrawScope.drawPieces(layer: PieceLayer, position: Position, transition: Transition, progress: Float, hidden: Square?) =
    with(layer) {
        transition.fading.forEach { (square, piece) -> draw(piece, geometry.topLeft(square), alpha = 1 - progress) }
        val moving = transition.motions.map { it.to }.toSet()
        for ((square, piece) in position.pieces()) {
            if (square !in moving && square != hidden) draw(piece, geometry.topLeft(square))
        }
        for (motion in transition.motions) {
            val start = geometry.topLeft(motion.from)
            draw(motion.piece, start + (geometry.topLeft(motion.to) - start) * progress)
        }
    }

/** An illegally dropped piece sliding from [finger] back to [from]. */
internal fun DrawScope.drawReturning(layer: PieceLayer, position: Position, from: Square, finger: Offset, progress: Float) = with(layer) {
    val piece = position.pieceAt(from) ?: return@with
    val start = finger - Offset(geometry.square / 2, geometry.square / 2)
    draw(piece, start + (geometry.topLeft(from) - start) * progress)
}

/** The dragged piece, larger and lifted toward its player so the finger does not hide it. */
internal fun DrawScope.drawLifted(layer: PieceLayer, position: Position, from: Square, finger: Offset) = with(layer) {
    val piece = position.pieceAt(from) ?: return@with
    val lift = geometry.square * if (upsideDown(piece)) 0.8f else -0.8f
    val size = geometry.square * 1.1f
    draw(piece, finger + Offset(-size / 2, lift - size / 2), size)
}

private fun DrawScope.drawPiece(painter: Painter, topLeft: Offset, size: Float, upsideDown: Boolean, alpha: Float) {
    translate(topLeft.x, topLeft.y) {
        rotate(if (upsideDown) 180f else 0f, Offset(size / 2, size / 2)) {
            with(painter) { draw(Size(size, size), alpha) }
        }
    }
}

internal fun DrawScope.drawArrows(geometry: BoardGeometry, arrows: List<BoardArrow>) {
    for (arrow in arrows) {
        val color = Color(arrow.color)
        val width = geometry.square * 0.16f * arrow.width
        val from = geometry.center(arrow.from)
        if (arrow.from == arrow.to) {
            drawCircle(color, geometry.square * 0.45f, from, style = Stroke(width / 2))
            continue
        }
        val to = geometry.center(arrow.to)
        val angle = atan2(to.y - from.y, to.x - from.x)
        val direction = Offset(cos(angle), sin(angle))
        val normal = Offset(-direction.y, direction.x)
        val head = width * 2.4f
        val base = to - direction * head
        // The shaft stops at the head so translucent colours do not overlap.
        drawLine(color, from + direction * (geometry.square * 0.3f), base, width, StrokeCap.Butt)
        val tip = Path().apply {
            moveTo(to.x, to.y)
            lineTo(base.x + normal.x * head * 0.6f, base.y + normal.y * head * 0.6f)
            lineTo(base.x - normal.x * head * 0.6f, base.y - normal.y * head * 0.6f)
            close()
        }
        drawPath(tip, color)
    }
}
