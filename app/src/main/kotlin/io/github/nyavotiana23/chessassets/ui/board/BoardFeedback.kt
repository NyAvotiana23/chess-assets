package io.github.nyavotiana23.chessassets.ui.board

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.PieceType
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import kotlin.math.abs

enum class FeedbackEvent { MOVE, CAPTURE, CHECK, CASTLE, PROMOTE, GAME_START, GAME_END, CLOCK_PRESS, LOW_TIME, FLAG, ILLEGAL }

/** The event of [move] played in [before], giving [after]. */
fun moveEvent(before: Position, move: Move, after: Position): FeedbackEvent {
    val type = before.pieceAt(move.from)?.type
    return when {
        Rules.isCheck(after) -> FeedbackEvent.CHECK
        move.promotion != null -> FeedbackEvent.PROMOTE
        type == PieceType.KING && abs(move.to.file - move.from.file) == 2 -> FeedbackEvent.CASTLE
        before.pieceAt(move.to) != null || (type == PieceType.PAWN && move.from.file != move.to.file) -> FeedbackEvent.CAPTURE
        else -> FeedbackEvent.MOVE
    }
}

private fun FeedbackEvent.sound(): Int? = when (this) {
    FeedbackEvent.MOVE -> R.raw.sound_move
    FeedbackEvent.CAPTURE -> R.raw.sound_capture
    FeedbackEvent.CHECK -> R.raw.sound_check
    FeedbackEvent.CASTLE -> R.raw.sound_castle
    FeedbackEvent.PROMOTE -> R.raw.sound_promote
    FeedbackEvent.GAME_START -> R.raw.sound_game_start
    FeedbackEvent.GAME_END -> R.raw.sound_game_end
    FeedbackEvent.CLOCK_PRESS -> R.raw.sound_clock
    FeedbackEvent.LOW_TIME -> R.raw.sound_low_time
    FeedbackEvent.FLAG -> R.raw.sound_flag
    FeedbackEvent.ILLEGAL -> null
}

private fun FeedbackEvent.audible(settings: AppSettings): Boolean = when (this) {
    FeedbackEvent.MOVE, FeedbackEvent.PROMOTE -> settings.sound.move
    FeedbackEvent.CAPTURE -> settings.sound.capture
    FeedbackEvent.CHECK -> settings.sound.check
    FeedbackEvent.CASTLE -> settings.sound.castle
    FeedbackEvent.GAME_START, FeedbackEvent.GAME_END -> settings.sound.gameEnd
    FeedbackEvent.CLOCK_PRESS -> settings.sound.clock && settings.clock.pressSound
    FeedbackEvent.LOW_TIME -> settings.sound.clock && settings.clock.lowTimeSound
    FeedbackEvent.FLAG -> settings.sound.clock && settings.clock.flagSound
    FeedbackEvent.ILLEGAL -> false
}

private fun FeedbackEvent.haptic(settings: AppSettings): Int? = when (this) {
    FeedbackEvent.CLOCK_PRESS -> HapticFeedbackConstants.VIRTUAL_KEY.takeIf { settings.clock.vibration }
    FeedbackEvent.FLAG -> HapticFeedbackConstants.LONG_PRESS.takeIf { settings.clock.vibration }
    FeedbackEvent.ILLEGAL -> HapticFeedbackConstants.LONG_PRESS.takeIf { settings.sound.vibration }
    FeedbackEvent.MOVE, FeedbackEvent.CAPTURE, FeedbackEvent.CHECK, FeedbackEvent.CASTLE, FeedbackEvent.PROMOTE ->
        HapticFeedbackConstants.CLOCK_TICK.takeIf { settings.sound.vibration }
    FeedbackEvent.GAME_START, FeedbackEvent.GAME_END, FeedbackEvent.LOW_TIME -> null
}

/** Sounds and haptics of the board and clock screens, filtered by the user settings. */
class BoardFeedback(context: Context, private val view: View) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    // A sound asked for before it is loaded is skipped; loading takes a few milliseconds.
    private val sounds: Map<FeedbackEvent, Int> =
        FeedbackEvent.entries.mapNotNull { event -> event.sound()?.let { event to pool.load(context, it, 1) } }.toMap()

    fun play(event: FeedbackEvent, settings: AppSettings) {
        if (event.audible(settings)) {
            val volume = settings.sound.volume.coerceIn(0f, 1f)
            sounds[event]?.let { pool.play(it, volume, volume, 1, 0, 1f) }
        }
        event.haptic(settings)?.let { view.performHapticFeedback(it) }
    }

    fun release() = pool.release()
}

/** A [BoardFeedback] released with the screen. */
@Composable
fun rememberBoardFeedback(): BoardFeedback {
    val context = LocalContext.current
    val view = LocalView.current
    val feedback = remember(view) { BoardFeedback(context.applicationContext, view) }
    DisposableEffect(feedback) { onDispose(feedback::release) }
    return feedback
}
