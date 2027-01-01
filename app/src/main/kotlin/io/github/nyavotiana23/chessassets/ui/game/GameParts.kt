package io.github.nyavotiana23.chessassets.ui.game

import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.GameOutcome
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.BoardThemes
import io.github.nyavotiana23.chessassets.ui.board.MaterialBalance
import io.github.nyavotiana23.chessassets.ui.board.PieceSets
import io.github.nyavotiana23.chessassets.ui.board.pieceName
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import kotlin.time.Duration.Companion.milliseconds

/** What the clock, local game and bot screens share. */

@get:StringRes
val GameOutcome.title: Int
    get() = when (this) {
        is GameOutcome.Win -> if (winner == Side.WHITE) R.string.play_white_wins else R.string.play_black_wins
        is GameOutcome.Draw -> R.string.play_draw
    }

@get:StringRes
val GameOutcome.reasonText: Int
    get() = when (this) {
        is GameOutcome.Win -> when (reason) {
            WinReason.CHECKMATE -> R.string.play_reason_checkmate
            WinReason.RESIGNATION -> R.string.play_reason_resignation
            WinReason.TIMEOUT -> R.string.play_reason_timeout
            WinReason.FORFEIT -> R.string.play_reason_forfeit
        }
        is GameOutcome.Draw -> when (reason) {
            DrawReason.STALEMATE -> R.string.play_reason_stalemate
            DrawReason.INSUFFICIENT_MATERIAL -> R.string.play_reason_material
            DrawReason.THREEFOLD -> R.string.play_reason_threefold
            DrawReason.FIVEFOLD -> R.string.play_reason_fivefold
            DrawReason.FIFTY_MOVES -> R.string.play_reason_fifty
            DrawReason.SEVENTY_FIVE_MOVES -> R.string.play_reason_seventy_five
            DrawReason.AGREEMENT -> R.string.play_reason_agreement
        }
    }

/**
 * Drives a screen with a clock: [onTick] on every frame while it is [running], [onBackground] when the app is left
 * (PRD F1.15; a rotation does not count), and the screen kept on while [keepScreenOn].
 */
@Composable
fun ClockEffects(running: Boolean, keepScreenOn: Boolean, onTick: () -> Unit, onBackground: () -> Unit) {
    val tick by rememberUpdatedState(onTick)
    LaunchedEffect(running) {
        while (running) withFrameNanos { tick() }
    }
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) onBackground()
    }
    val view = LocalView.current
    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
}

/** A player's line beside the board: name, [status], captured pieces and clock (DESIGN §5.4). */
@Composable
fun PlayerBar(name: String, side: Side, position: Position, clock: ClockState?, over: Boolean, status: String? = null) {
    val balance = MaterialBalance.of(position)
    val board = LocalAppSettings.current.board
    val pieceSet = PieceSets.byId(board.pieceSetId)
    // Captured pieces lie on a square of the board, so that both colours show on both app themes.
    val square = BoardThemes.resolve(board).let { if (side == Side.WHITE) it.light else it.dark }
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget).padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(name, style = ChessAssetsType.titleM, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (status != null) {
                    Text(
                        status,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        ChessAssetsTheme.colors.textMuted,
                        style = ChessAssetsType.label,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                balance.captured(side).forEach { type ->
                    val piece = Piece(side.opposite, type)
                    Image(painterResource(pieceSet.drawable(piece)), pieceName(piece), Modifier.background(square).size(Spacing.m))
                }
                val advantage = balance.advantage(side)
                if (advantage > 0) Text("+$advantage", Modifier.padding(start = Spacing.xxs), style = ChessAssetsType.bodyS)
            }
        }
        if (clock != null) ClockChip(clock, side, over)
    }
}

@Composable
private fun ClockChip(clock: ClockState, side: Side, over: Boolean) {
    val settings = LocalAppSettings.current.clock
    val colors = ChessAssetsTheme.colors
    val active = clock.active == side && !clock.paused && !over
    val low = clock.isLowTime(side, settings.lowTimeThresholdMs.milliseconds)
    val text = formatClock(clock[side].remaining, clock.showsTenths(side, settings.tenthsThresholdMs.milliseconds))
    val owner = stringResource(if (side == Side.WHITE) R.string.play_white else R.string.play_black)
    val description = stringResource(R.string.clock_half, owner, text)
    Surface(
        color = when {
            clock.flagged == side -> colors.danger
            active && low -> colors.warning
            active -> colors.accent
            else -> colors.surfaceRaised
        },
        contentColor = if (clock.flagged == side || active) colors.onAccent else colors.text,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(text, Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xxs), style = ChessAssetsType.titleL)
    }
}
