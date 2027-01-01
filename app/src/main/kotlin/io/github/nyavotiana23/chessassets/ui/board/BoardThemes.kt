package io.github.nyavotiana23.chessassets.ui.board

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.BoardSettings

/** [light] and [dark] are the square colours; for a texture they are its average, used for coordinates. */
sealed interface BoardTheme {
    val id: String
    val nameRes: Int
    val light: Color
    val dark: Color

    data class Colors(
        override val id: String,
        @param:StringRes override val nameRes: Int,
        override val light: Color,
        override val dark: Color,
    ) : BoardTheme

    data class Texture(
        override val id: String,
        @param:StringRes override val nameRes: Int,
        override val light: Color,
        override val dark: Color,
        @param:DrawableRes val lightRes: Int,
        @param:DrawableRes val darkRes: Int,
    ) : BoardTheme
}

/** The board themes of DESIGN §3.1. */
object BoardThemes {
    val all: List<BoardTheme> = listOf(
        BoardTheme.Colors("brown", R.string.board_theme_brown, Color(0xFFF0D9B5), Color(0xFFB58863)),
        BoardTheme.Colors("green", R.string.board_theme_green, Color(0xFFEEEED2), Color(0xFF769656)),
        BoardTheme.Colors("blue", R.string.board_theme_blue, Color(0xFFDEE3E6), Color(0xFF8CA2AD)),
        BoardTheme.Colors("slate", R.string.board_theme_slate, Color(0xFFD9D9D9), Color(0xFF7D8796)),
        BoardTheme.Colors("olive", R.string.board_theme_olive, Color(0xFFE8E6C8), Color(0xFF8F9A5B)),
        BoardTheme.Colors("coral", R.string.board_theme_coral, Color(0xFFF3E3D3), Color(0xFFC77C6B)),
        BoardTheme.Colors("ice", R.string.board_theme_ice, Color(0xFFE8F0F5), Color(0xFF9DB7C9)),
        BoardTheme.Colors("sand", R.string.board_theme_sand, Color(0xFFF2E6CF), Color(0xFFC9A877)),
        BoardTheme.Colors("night", R.string.board_theme_night, Color(0xFF5A6270), Color(0xFF353B45)),
        BoardTheme.Colors("tournament", R.string.board_theme_tournament, Color(0xFFF4F1E4), Color(0xFF5E8C61)),
        BoardTheme.Texture(
            "wood",
            R.string.board_theme_wood,
            Color(0xFFDEBC86),
            Color(0xFF96663E),
            R.drawable.board_wood_light,
            R.drawable.board_wood_dark,
        ),
        BoardTheme.Texture(
            "marble",
            R.string.board_theme_marble,
            Color(0xFFE8E6E0),
            Color(0xFF5C6C68),
            R.drawable.board_marble_light,
            R.drawable.board_marble_dark,
        ),
    )

    /** The theme chosen in [settings], the user's two colours included. */
    fun resolve(settings: BoardSettings): BoardTheme = if (settings.themeId == BoardSettings.CUSTOM_THEME_ID) {
        BoardTheme.Colors(
            BoardSettings.CUSTOM_THEME_ID,
            R.string.board_theme_custom,
            Color(settings.customLightSquare),
            Color(settings.customDarkSquare),
        )
    } else {
        all.firstOrNull { it.id == settings.themeId } ?: all.first()
    }

    /** True when two custom squares are too alike to tell apart; show a warning. */
    fun tooSimilar(light: Color, dark: Color): Boolean {
        val a = light.luminance() + 0.05f
        val b = dark.luminance() + 0.05f
        return maxOf(a, b) / minOf(a, b) < 1.3f
    }
}
