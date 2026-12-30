package io.github.nyavotiana23.chessassets.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton

private const val ALPHA_MASK = 0xFF000000L
private const val RGB_MASK = 0x00FFFFFFL

/** "#F0D9B5" or "F0D9B5" to RGB, null when it is not six hex digits. */
fun parseHex(text: String): Long? {
    val digits = text.trim().removePrefix("#")
    return digits.takeIf { it.length == 6 && it.all { c -> c.digitToIntOrNull(16) != null } }?.toLong(16)
}

fun hexOf(color: Long): String = "#%06X".format(color and RGB_MASK)

/** HSV sliders and a hex field. The transparency of [initial] is kept. */
@Composable
fun ColorPickerDialog(title: String, initial: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val alpha = initial and ALPHA_MASK
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(Color(initial).toArgb(), it) } }
    var hue by remember { mutableStateOf(start[0]) }
    var saturation by remember { mutableStateOf(start[1]) }
    var value by remember { mutableStateOf(start[2]) }
    var hex by remember { mutableStateOf(hexOf(initial)) }
    val rgb = parseHex(hex) ?: (initial and RGB_MASK)

    fun fromSliders() {
        hex = hexOf(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)).toLong())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Box(Modifier.fillMaxWidth().height(48.dp).background(Color(ALPHA_MASK or rgb)))
                Channel(R.string.settings_hue, hue, 360f) {
                    hue = it
                    fromSliders()
                }
                Channel(R.string.settings_saturation, saturation, 1f) {
                    saturation = it
                    fromSliders()
                }
                Channel(R.string.settings_brightness, value, 1f) {
                    value = it
                    fromSliders()
                }
                OutlinedTextField(
                    hex,
                    { text ->
                        hex = text.take(7)
                        parseHex(hex)?.let {
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV((ALPHA_MASK or it).toInt(), hsv)
                            hue = hsv[0]
                            saturation = hsv[1]
                            value = hsv[2]
                        }
                    },
                    label = { Text(stringResource(R.string.settings_hex)) },
                    isError = parseHex(hex) == null,
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(stringResource(R.string.action_ok), { onPick(alpha or rgb) }, enabled = parseHex(hex) != null)
        },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}

@Composable
private fun Channel(label: Int, current: Float, max: Float, onChange: (Float) -> Unit) {
    val name = stringResource(label)
    Text(name)
    Slider(current, onChange, Modifier.semantics { contentDescription = name }, valueRange = 0f..max)
}
