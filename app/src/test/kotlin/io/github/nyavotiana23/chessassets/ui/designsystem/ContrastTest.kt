package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** DESIGN §2.2: WCAG AA, 4.5 for body text and 3 for large text and icons. */
class ContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (high + 0.05) / (low + 0.05)
    }

    @Test
    fun tokensMeetWcagAa() {
        for (c in listOf(DarkColors, LightColors)) {
            for (ground in listOf(c.bg, c.surface)) {
                assertTrue(ratio(c.text, ground) >= 4.5)
                assertTrue(ratio(c.textMuted, ground) >= 4.5)
                listOf(c.accent, c.success, c.danger, c.warning, c.info).forEach { assertTrue(ratio(it, ground) >= 3.0, "$it on $ground") }
            }
            assertTrue(ratio(c.onAccent, c.accent) >= 4.5)
        }
    }
}
