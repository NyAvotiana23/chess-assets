package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.WinChances
import kotlin.math.roundToInt

/**
 * The review graph: winning chances after each ply, White below the curve and Black above.
 * [current] and the value given to [onSelect] are indices in [evals].
 */
@Composable
fun EvalGraph(evals: List<EngineScore>, current: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val select by rememberUpdatedState(onSelect)
    val description = stringResource(R.string.board_eval_graph)
    val accent = MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .fillMaxWidth()
            .height(96.dp)
            .semantics { contentDescription = description }
            .pointerInput(evals.size) {
                detectTapGestures { tap ->
                    if (evals.isNotEmpty()) {
                        val step = size.width / maxOf(1f, evals.size - 1f)
                        select((tap.x / step).roundToInt().coerceIn(0, evals.lastIndex))
                    }
                }
            },
    ) {
        drawRect(EvalBlack)
        if (evals.isEmpty()) return@Canvas
        val step = size.width / maxOf(1, evals.size - 1)
        fun point(i: Int) = Offset(i * step, size.height * (1 - (WinChances.of(evals[i]) / 100).toFloat()))
        val area = Path().apply {
            moveTo(0f, size.height)
            evals.indices.forEach { lineTo(point(it).x, point(it).y) }
            lineTo((evals.size - 1) * step, size.height)
            close()
        }
        drawPath(area, EvalWhite)
        val line = Path().apply {
            evals.indices.forEach { if (it == 0) moveTo(point(0).x, point(0).y) else lineTo(point(it).x, point(it).y) }
        }
        drawPath(line, accent, style = Stroke(1.5.dp.toPx()))
        drawLine(accent.copy(alpha = 0.4f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
        if (current != null && current in evals.indices) {
            drawLine(accent, Offset(point(current).x, 0f), Offset(point(current).x, size.height), 2.dp.toPx())
            drawCircle(accent, 3.dp.toPx(), point(current))
        }
    }
}
