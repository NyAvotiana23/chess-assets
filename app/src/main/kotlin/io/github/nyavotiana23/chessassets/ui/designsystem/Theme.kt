package io.github.nyavotiana23.chessassets.ui.designsystem

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.nyavotiana23.chessassets.core.model.ThemeMode

private fun ColorScheme.from(c: ChessAssetsColors) = copy(
    primary = c.accent,
    onPrimary = c.onAccent,
    primaryContainer = c.accent,
    onPrimaryContainer = c.onAccent,
    secondary = c.accent,
    onSecondary = c.onAccent,
    secondaryContainer = c.surfaceRaised,
    onSecondaryContainer = c.text,
    tertiary = c.info,
    onTertiary = c.bg,
    background = c.bg,
    onBackground = c.text,
    surface = c.bg,
    onSurface = c.text,
    surfaceVariant = c.surfaceRaised,
    onSurfaceVariant = c.textMuted,
    surfaceContainerLowest = c.bg,
    surfaceContainerLow = c.surface,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.surfaceRaised,
    surfaceContainerHighest = c.surfaceRaised,
    surfaceTint = c.surface,
    outline = c.outline,
    outlineVariant = c.outline,
    error = c.danger,
    onError = c.bg,
)

/** 8 dp for fields and chips, 12 dp for cards and sheets. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

object ChessAssetsTheme {
    val colors: ChessAssetsColors
        @Composable get() = LocalChessAssetsColors.current
}

@Composable
fun ChessAssetsTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    // Full-screen parts such as the clock have no Material surface to set the content colour; its default is black.
    CompositionLocalProvider(LocalChessAssetsColors provides colors, LocalContentColor provides colors.text) {
        MaterialTheme(
            colorScheme = (if (dark) darkColorScheme() else lightColorScheme()).from(colors),
            typography = ChessAssetsTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
