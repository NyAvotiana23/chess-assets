package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colour tokens of DESIGN §2. Components use these or the Material roles, never raw hex values. */
@Immutable
data class ChessAssetsColors(
    val bg: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val outline: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val danger: Color,
    val warning: Color,
    val info: Color,
)

val DarkColors = ChessAssetsColors(
    bg = Color(0xFF131416),
    surface = Color(0xFF1C1E21),
    surfaceRaised = Color(0xFF26292D),
    outline = Color(0xFF363A3F),
    text = Color(0xFFECE9E2),
    textMuted = Color(0xFFA3A099),
    accent = Color(0xFFC9A45C),
    onAccent = Color(0xFF1A1608),
    success = Color(0xFF6FAF6B),
    danger = Color(0xFFE0604F),
    warning = Color(0xFFE3A93B),
    info = Color(0xFF7FA7C9),
)

val LightColors = ChessAssetsColors(
    bg = Color(0xFFF5F3EE),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFECE8DF),
    outline = Color(0xFFD6D1C6),
    text = Color(0xFF1B1C1E),
    textMuted = Color(0xFF5F5C55),
    accent = Color(0xFF8A6A2B),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF3E7D3A),
    danger = Color(0xFFB83A2B),
    warning = Color(0xFF9A6A10),
    info = Color(0xFF3F6E95),
)

val LocalChessAssetsColors = staticCompositionLocalOf { DarkColors }
