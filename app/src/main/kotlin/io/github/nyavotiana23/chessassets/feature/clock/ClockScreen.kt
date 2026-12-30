package io.github.nyavotiana23.chessassets.feature.clock

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.ResultPicker
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.StepperField
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@Composable
fun ClockScreenRoute(onClose: () -> Unit, viewModel: ClockViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val feedback = rememberBoardFeedback()
    val settings by rememberUpdatedState(state.settings)
    val snackbar = remember { SnackbarHostState() }
    val resources by rememberUpdatedState(LocalResources.current)
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ClockEffect.Feedback -> feedback.play(effect.event, settings)
                is ClockEffect.Message -> snackbar.showSnackbar(resources.getString(effect.text))
                ClockEffect.Close -> close()
            }
        }
    }
    val running = state.clock?.running == true
    LaunchedEffect(running) {
        while (running) {
            withFrameNanos { }
            viewModel.onAction(ClockAction.Tick)
        }
    }
    val activity = LocalActivity.current
    // A rotation recreates the activity: the clock keeps running then (PRD F1.15).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) viewModel.onAction(ClockAction.Background)
    }
    val view = LocalView.current
    DisposableEffect(view, running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    Box(Modifier.fillMaxSize()) {
        ClockScreen(state, viewModel::onAction, onClose)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun ClockScreen(state: ClockUiState, onAction: (ClockAction) -> Unit, onClose: () -> Unit) {
    val clock = state.clock
    when {
        state.view == ClockView.BUILDER -> {
            BackHandler { onAction(ClockAction.ShowPicker) }
            ScreenScaffold(stringResource(R.string.clock_custom), { onAction(ClockAction.ShowPicker) }) {
                TimeControlBuilder(
                    state.builder,
                    { onAction(ClockAction.ChangeBuilder(it)) },
                    { onAction(ClockAction.UseBuilder) },
                    { onAction(ClockAction.SaveBuilder) },
                )
            }
        }
        state.view == ClockView.PICKER || clock == null -> {
            BackHandler { onAction(ClockAction.ClosePicker) }
            ScreenScaffold(stringResource(R.string.clock_time_control), { onAction(ClockAction.ClosePicker) }) {
                TimeControlPicker(state.saved, state.control, onAction)
            }
        }
        else -> {
            BackHandler {
                onAction(ClockAction.Background)
                onClose()
            }
            Immersive()
            ClockFace(state, clock, onAction)
            ClockDialogs(state, clock, onAction)
        }
    }
}

@Composable
private fun Immersive() {
    val view = LocalView.current
    DisposableEffect(view) {
        val controller = (view.context.findActivity())?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun ClockFace(state: ClockUiState, clock: ClockState, onAction: (ClockAction) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(ChessAssetsTheme.colors.bg)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                Half(state, clock, Side.BLACK, onAction, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.width(Sizes.touchTarget).fillMaxHeight(), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                    Strip(state, clock, onAction)
                }
                Half(state, clock, Side.WHITE, onAction, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Half(state, clock, Side.BLACK, onAction, Modifier.weight(1f).fillMaxWidth().rotate(180f))
                Row(Modifier.fillMaxWidth().height(Sizes.touchTarget), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    Strip(state, clock, onAction)
                }
                Half(state, clock, Side.WHITE, onAction, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Half(state: ClockUiState, clock: ClockState, side: Side, onAction: (ClockAction) -> Unit, modifier: Modifier) {
    val colors = ChessAssetsTheme.colors
    val flagged = clock.flagged == side
    val active = clock.active == side && clock.flagged == null
    val low = clock.isLowTime(side, state.settings.clock.lowTimeThresholdMs.milliseconds)
    val background: Color = when {
        flagged -> colors.danger
        active && low -> colors.warning
        active -> colors.accent
        else -> colors.surface
    }
    val ink = when {
        flagged || active -> colors.onAccent
        low -> colors.warning
        else -> colors.textMuted
    }
    val tenths = clock.showsTenths(side, state.settings.clock.tenthsThresholdMs.milliseconds)
    val text = formatClock(clock[side].remaining, tenths)
    val name = stringResource(if (side == Side.WHITE) R.string.clock_white else R.string.clock_black)
    val description = stringResource(if (flagged) R.string.clock_half_flag else R.string.clock_half, name, text)
    BoxWithConstraints(
        modifier
            .background(background)
            .clickable { onAction(ClockAction.Press(side)) }
            .semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // Sized from the space, not from the font scale: the digits fill the half.
        val size = with(LocalDensity.current) { minOf(maxWidth / (maxOf(text.length, 4) * 0.62f), maxHeight * 0.5f).toSp() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, color = ink, style = ChessAssetsType.clock, fontSize = size, maxLines = 1)
            val delay = clock[side].delayRemaining
            if (active && delay.isPositive()) Text(formatClock(delay, false), color = ink, style = ChessAssetsType.titleL)
            if (flagged) Icon(Icons.Rounded.Flag, null, tint = ink)
            Text(name, color = ink, style = ChessAssetsType.label)
        }
    }
}

@Composable
private fun Strip(state: ClockUiState, clock: ClockState, onAction: (ClockAction) -> Unit) {
    Counter(clock.black.moves)
    val running = clock.running
    StripButton(
        if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        stringResource(if (running) R.string.clock_pause else R.string.clock_resume),
        enabled = running || clock.paused,
    ) { onAction(ClockAction.PauseResume) }
    StripButton(Icons.Rounded.RestartAlt, stringResource(R.string.clock_reset)) { onAction(ClockAction.AskReset) }
    if (state.tournament) {
        StripButton(Icons.Rounded.Stop, stringResource(R.string.clock_stop)) { onAction(ClockAction.Stop) }
    } else {
        StripButton(Icons.Rounded.SwapVert, stringResource(R.string.clock_swap), !running) { onAction(ClockAction.Swap) }
    }
    StripButton(Icons.Rounded.Timer, stringResource(R.string.clock_time_control)) { onAction(ClockAction.ShowPicker) }
    val sound = state.settings.sound.clock
    StripButton(
        if (sound) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
        stringResource(if (sound) R.string.clock_sound_off else R.string.clock_sound_on),
    ) { onAction(ClockAction.ToggleSound) }
    Counter(clock.white.moves)
}

@Composable
private fun Counter(moves: Int) {
    val description = stringResource(R.string.clock_move_count, moves)
    Text(
        "$moves",
        Modifier.semantics { contentDescription = description },
        ChessAssetsTheme.colors.textMuted,
        style = ChessAssetsType.titleM,
    )
}

@Composable
private fun StripButton(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) { Icon(icon, description) }
}

@Composable
private fun ClockDialogs(state: ClockUiState, clock: ClockState, onAction: (ClockAction) -> Unit) {
    val dismiss = { onAction(ClockAction.Dismiss) }
    if (state.confirmReset) {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.clock_reset_title)) },
            confirmButton = { TextButton(stringResource(R.string.clock_reset), { onAction(ClockAction.Reset) }) },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), dismiss) },
        )
    }
    if (state.pickingResult) {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.clock_result_title)) },
            text = { Surface { ResultPicker({ onAction(ClockAction.Record(it)) }) } },
            confirmButton = {},
            dismissButton = { TextButton(stringResource(R.string.action_cancel), dismiss) },
        )
    }
    if (state.absent.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { onAction(ClockAction.Withdraw(false)) },
            title = { Text(stringResource(R.string.t_forfeit_title)) },
            text = { Text(stringResource(R.string.t_forfeit_next, state.absent.joinToString { it.fullName })) },
            confirmButton = { TextButton(stringResource(R.string.t_withdraw), { onAction(ClockAction.Withdraw(true)) }) },
            dismissButton = { TextButton(stringResource(R.string.t_keep_playing), { onAction(ClockAction.Withdraw(false)) }) },
        )
    }
    state.editing?.let { side -> EditDialog(side, clock, onAction) }
}

/** The arbiter's correction of one side (PRD F1.7). */
@Composable
private fun EditDialog(side: Side, clock: ClockState, onAction: (ClockAction) -> Unit) {
    val total = remember(side) { clock[side].remaining.inWholeSeconds.toInt() }
    var h by remember(side) { mutableIntStateOf(total / 3600) }
    var m by remember(side) { mutableIntStateOf(total / 60 % 60) }
    var s by remember(side) { mutableIntStateOf(total % 60) }
    var moves by remember(side) { mutableIntStateOf(clock[side].moves) }
    AlertDialog(
        onDismissRequest = { onAction(ClockAction.Dismiss) },
        title = { Text(stringResource(if (side == Side.WHITE) R.string.clock_edit_white else R.string.clock_edit_black)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                EditRow(R.string.clock_hours) { StepperField(h, { h = it }, range = 0..99) }
                EditRow(R.string.clock_minutes) { StepperField(m, { m = it }, range = 0..59) }
                EditRow(R.string.clock_seconds) { StepperField(s, { s = it }, range = 0..59) }
                EditRow(R.string.clock_moves) { StepperField(moves, { moves = it }, range = 0..999) }
            }
        },
        confirmButton = {
            TextButton(stringResource(R.string.action_ok), {
                onAction(ClockAction.Adjust(side, h.hours + m.minutes + s.seconds, moves))
            })
        },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), { onAction(ClockAction.Dismiss) }) },
    )
}

@Composable
private fun EditRow(label: Int, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        content()
    }
}
