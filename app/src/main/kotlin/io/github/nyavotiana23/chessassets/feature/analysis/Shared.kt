package io.github.nyavotiana23.chessassets.feature.analysis

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.nyavotiana23.chessassets.core.chess.EngineOptions
import io.github.nyavotiana23.chessassets.core.model.EngineSettings
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Helpers shared by the analysis, bot, editor and library screens. */

fun EngineSettings.engineOptions(): EngineOptions =
    EngineOptions(threads ?: (Runtime.getRuntime().availableProcessors() - 1).coerceAtLeast(1), hashMb)

/** The PGN date tag, "2026.12.30". */
fun pgnDate(millis: Long): String = SimpleDateFormat("yyyy.MM.dd", Locale.ROOT).format(Date(millis))

fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, null))
}

fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))
}

fun Context.clipboardText(): String? =
    getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()

private val TWO_PANE_WIDTH = 600.dp

/**
 * One scrolling column on a phone held upright; board left and panel right from 600 dp (DESIGN §6).
 * [board] receives a modifier that keeps it within the screen.
 */
@Composable
fun BoardLayout(
    modifier: Modifier = Modifier,
    board: @Composable ColumnScope.(Modifier) -> Unit,
    panel: @Composable ColumnScope.(wide: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= TWO_PANE_WIDTH) {
            // Room is kept above and below the board for the player bars.
            val side = min(maxHeight - 104.dp, maxWidth * 0.6f)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(side.coerceAtLeast(160.dp)).verticalScroll(rememberScrollState())) { board(Modifier) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xs)) { panel(true) }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                board(Modifier)
                panel(false)
            }
        }
    }
}
