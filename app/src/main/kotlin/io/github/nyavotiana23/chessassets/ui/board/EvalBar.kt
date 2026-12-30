package io.github.nyavotiana23.chessassets.ui.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.WinChances
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import java.util.Locale
import kotlin.math.abs

internal val EvalWhite = Color(0xFFECE9E2)
internal val EvalBlack = Color(0xFF2B2B2B)

/** "+0.8", "−2.3", "M3", "−M2"; scores are from White's point of view. */
fun evalLabel(score: EngineScore): String = when (score) {
    is EngineScore.Cp -> {
        val pawns = String.format(Locale.ROOT, "%.1f", abs(score.value) / 100.0)
        when {
            pawns == "0.0" -> pawns
            score.value > 0 -> "+$pawns"
            else -> "−$pawns"
        }
    }
    is EngineScore.Mate -> (if (score.moves < 0) "−M" else "M") + abs(score.moves)
}

/** Winning chances bar, White filling from its side of the board. Give it a size (e.g. 20 dp wide). */
@Composable
fun EvalBar(score: EngineScore?, modifier: Modifier = Modifier, orientation: Side = Side.WHITE, vertical: Boolean = true) {
    val target = score?.let { (WinChances.of(it) / 100).toFloat() } ?: 0.5f
    val share by animateFloatAsState(target, tween(250), label = "eval")
    val label = score?.let(::evalLabel).orEmpty()
    val description = stringResource(R.string.board_eval_bar, label)
    val whiteAhead = target >= 0.5f
    // Where White's part starts: the bottom (or left) when White is at the bottom.
    val whiteFirst = orientation == Side.WHITE
    Box(modifier.clearAndSetSemantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(EvalBlack)
            if (vertical) {
                val height = size.height * share
                drawRect(EvalWhite, Offset(0f, if (whiteFirst) size.height - height else 0f), Size(size.width, height))
            } else {
                val width = size.width * share
                drawRect(EvalWhite, Offset(if (whiteFirst) 0f else size.width - width, 0f), Size(width, size.height))
            }
        }
        // The label sits at the end of the leading side.
        val atStart = whiteAhead == whiteFirst
        val alignment = when {
            vertical -> if (atStart) Alignment.BottomCenter else Alignment.TopCenter
            else -> if (atStart) Alignment.CenterStart else Alignment.CenterEnd
        }
        Text(
            // The narrow vertical bar drops the sign; the side shows it.
            if (vertical) label.trimStart('+', '−') else label,
            Modifier.align(alignment).padding(2.dp),
            color = if (whiteAhead) EvalBlack else EvalWhite,
            style = ChessAssetsType.label.copy(fontSize = 10.sp),
            maxLines = 1,
        )
    }
}
