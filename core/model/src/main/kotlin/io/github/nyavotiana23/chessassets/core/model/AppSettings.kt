package io.github.nyavotiana23.chessassets.core.model

import kotlinx.serialization.Serializable

/** Every user setting of PRD F10. Colours are 0xAARRGGBB. */
@Serializable
data class AppSettings(
    val board: BoardSettings = BoardSettings(),
    val gameplay: GameplaySettings = GameplaySettings(),
    val sound: SoundSettings = SoundSettings(),
    val engine: EngineSettings = EngineSettings(),
    val clock: ClockSettings = ClockSettings(),
    val review: ReviewThresholds = ReviewThresholds(),
    val language: AppLanguage = AppLanguage.SYSTEM,
    val theme: ThemeMode = ThemeMode.DARK,
    val keepScreenOn: Boolean = true,
)

@Serializable
data class BoardSettings(
    /** Preset id from DESIGN §3.1 ("brown", "green", ...), a texture id ("wood", "marble") or [CUSTOM_THEME_ID]. */
    val themeId: String = "brown",
    val customLightSquare: Long = 0xFFF0D9B5,
    val customDarkSquare: Long = 0xFFB58863,
    val pieceSetId: String = "cburnett",
    val coordinates: CoordinatesMode = CoordinatesMode.INSIDE,
    val highlights: HighlightColors = HighlightColors(),
    val showLegalMoves: Boolean = true,
    val showEngineArrows: Boolean = true,
) {
    companion object {
        const val CUSTOM_THEME_ID = "custom"
    }
}

@Serializable
data class HighlightColors(
    val lastMove: Long = 0x66C9A45C,
    val selected: Long = 0x99C9A45C,
    val check: Long = 0xFFE0604F,
    val legalMove: Long = 0x40000000,
    val premove: Long = 0x807FA7C9,
    val engineArrow: Long = 0xCC6FAF6B,
    val userArrow: Long = 0xCCC9A45C,
)

@Serializable
enum class CoordinatesMode { OFF, INSIDE, OUTSIDE }

@Serializable
enum class OrientationMode { FIXED_WHITE, FIXED_BLACK, AUTO_FLIP, TABLE }

@Serializable
enum class MoveInput { DRAG, TAP, BOTH }

@Serializable
enum class AnimationSpeed(val millis: Int) { OFF(0), FAST(100), NORMAL(180), SLOW(300) }

@Serializable
data class GameplaySettings(
    val orientation: OrientationMode = OrientationMode.FIXED_WHITE,
    val moveInput: MoveInput = MoveInput.BOTH,
    val autoQueen: Boolean = false,
    val moveConfirmation: Boolean = false,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    /** Premoves against the bot. */
    val premoves: Boolean = false,
    /** PRD F7.4: in table mode both players confirm a takeback. */
    val confirmTakeback: Boolean = true,
)

@Serializable
data class SoundSettings(
    val move: Boolean = true,
    val capture: Boolean = true,
    val check: Boolean = true,
    val castle: Boolean = true,
    val gameEnd: Boolean = true,
    val clock: Boolean = true,
    /** 0.0 to 1.0. */
    val volume: Float = 1f,
    val vibration: Boolean = true,
)

@Serializable
data class EngineSettings(
    /** null = number of cores minus one. */
    val threads: Int? = null,
    val hashMb: Int = 128,
    val botTimePerMoveMs: Long = 2_000,
    val multiPv: Int = 3,
    val reviewTimePerMoveMs: Long = 1_000,
)

@Serializable
data class ClockSettings(
    val lowTimeThresholdMs: Long = 10_000,
    /** Tenths of a second are shown below this. */
    val tenthsThresholdMs: Long = 20_000,
    val pressSound: Boolean = true,
    val lowTimeSound: Boolean = true,
    val flagSound: Boolean = true,
    val vibration: Boolean = true,
)

/** Drop in the mover's winning chances, in percentage points (PRD F6.4). */
@Serializable
data class ReviewThresholds(val blunder: Int = 15, val mistake: Int = 10, val inaccuracy: Int = 5)

@Serializable
enum class AppLanguage(val tag: String?) { SYSTEM(null), FR("fr"), EN("en") }

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }
