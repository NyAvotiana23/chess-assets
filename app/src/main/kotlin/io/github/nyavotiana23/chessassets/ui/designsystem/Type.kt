package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.nyavotiana23.chessassets.R

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

val InterDisplay = FontFamily(Font(R.font.inter_display_semibold, FontWeight.SemiBold))

private const val TABULAR = "tnum"

private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
    fontFamily = Inter,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    fontFeatureSettings = TABULAR,
)

/** The text styles of DESIGN §2.3. All use tabular figures. */
object ChessAssetsType {
    val display = style(40, 48, FontWeight.SemiBold)
    val titleL = style(24, 32, FontWeight.SemiBold)
    val titleM = style(18, 24, FontWeight.SemiBold)
    val body = style(16, 24, FontWeight.Normal)
    val bodyS = style(14, 20, FontWeight.Normal)
    val label = style(13, 16, FontWeight.Medium)
    val monoMove = style(15, 22, FontWeight.Medium)

    /** Clock digits; the size is set by the screen to fill the clock half. */
    val clock = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR)
}

val ChessAssetsTypography = Typography(
    displayLarge = ChessAssetsType.display,
    displayMedium = ChessAssetsType.display,
    displaySmall = ChessAssetsType.display,
    headlineLarge = ChessAssetsType.titleL,
    headlineMedium = ChessAssetsType.titleL,
    headlineSmall = ChessAssetsType.titleL,
    titleLarge = ChessAssetsType.titleL,
    titleMedium = ChessAssetsType.titleM,
    titleSmall = ChessAssetsType.label,
    bodyLarge = ChessAssetsType.body,
    bodyMedium = ChessAssetsType.bodyS,
    bodySmall = ChessAssetsType.bodyS,
    labelLarge = ChessAssetsType.label,
    labelMedium = ChessAssetsType.label,
    labelSmall = ChessAssetsType.label,
)
