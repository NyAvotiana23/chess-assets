package io.github.nyavotiana23.chessassets.feature.play

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.model.OrientationMode
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.clock.BuilderState
import io.github.nyavotiana23.chessassets.feature.clock.PresetChips
import io.github.nyavotiana23.chessassets.feature.clock.TimeControlBuilder
import io.github.nyavotiana23.chessassets.feature.clock.formatClock
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.MaterialBalance
import io.github.nyavotiana23.chessassets.ui.board.MoveStrip
import io.github.nyavotiana23.chessassets.ui.board.MoveTable
import io.github.nyavotiana23.chessassets.ui.board.PieceSets
import io.github.nyavotiana23.chessassets.ui.board.pieceName
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun PlayScreenRoute(onBack: () -> Unit, onAnalyse: (String) -> Unit, onSettings: () -> Unit, viewModel: PlayViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val feedback = rememberBoardFeedback()
    val settings by rememberUpdatedState(state.settings)
    val context = LocalContext.current
    val analyse by rememberUpdatedState(onAnalyse)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is PlayEffect.Feedback -> feedback.play(effect.event, settings)
                is PlayEffect.Analyse -> analyse(effect.gameId)
                is PlayEffect.Share -> {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, effect.pgn)
                    context.startActivity(Intent.createChooser(send, null))
                }
            }
        }
    }
    val running = state.clock?.running == true
    LaunchedEffect(running) {
        while (running) {
            withFrameNanos { }
            viewModel.onAction(PlayAction.Tick)
        }
    }
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) viewModel.onAction(PlayAction.Background)
    }
    val view = LocalView.current
    val keepOn = state.started && state.ending == null && state.settings.keepScreenOn
    DisposableEffect(view, keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }
    PlayScreen(state, viewModel::onAction, onBack, onSettings)
}

@Composable
fun PlayScreen(state: PlayUiState, onAction: (PlayAction) -> Unit, onBack: () -> Unit, onSettings: () -> Unit) {
    val builder = state.setup.builder
    when {
        !state.started && builder != null -> {
            val close = { onAction(PlayAction.ChangeSetup(state.setup.copy(builder = null))) }
            BackHandler(onBack = close)
            ScreenScaffold(stringResource(R.string.clock_custom), close) {
                TimeControlBuilder(
                    builder,
                    { onAction(PlayAction.ChangeSetup(state.setup.copy(builder = it))) },
                    { onAction(PlayAction.ChangeSetup(state.setup.copy(builder = null, control = builder.toControl()))) },
                    onSave = null,
                )
            }
        }
        !state.started -> ScreenScaffold(stringResource(R.string.home_play), onBack) { Setup(state.setup, onAction) }
        else -> ScreenScaffold(stringResource(R.string.home_play), onBack) {
            Game(state, onAction, onSettings)
            Dialog(state, onAction)
        }
    }
}

private fun OrientationMode.label(): Int = when (this) {
    OrientationMode.FIXED_WHITE -> R.string.play_orientation_white
    OrientationMode.FIXED_BLACK -> R.string.play_orientation_black
    OrientationMode.AUTO_FLIP -> R.string.play_orientation_auto
    OrientationMode.TABLE -> R.string.play_orientation_table
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Setup(setup: SetupState, onAction: (PlayAction) -> Unit) {
    var white by rememberSaveable { mutableStateOf("") }
    var black by rememberSaveable { mutableStateOf("") }
    val defaultWhite = stringResource(R.string.play_white)
    val defaultBlack = stringResource(R.string.play_black)
    val change = { changed: SetupState -> onAction(PlayAction.ChangeSetup(changed)) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.l)) {
        if (setup.invalidFen) {
            Text(stringResource(R.string.play_invalid_fen), Modifier.padding(Spacing.m), ChessAssetsTheme.colors.warning)
        }
        NameField(white, R.string.play_white_name) { white = it }
        NameField(black, R.string.play_black_name) { black = it }
        SectionHeader(stringResource(R.string.play_orientation))
        FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
            OrientationMode.entries.forEach { mode ->
                FilterChip(setup.orientation == mode, { change(setup.copy(orientation = mode)) }, { Text(stringResource(mode.label())) })
            }
        }
        SectionHeader(stringResource(R.string.play_clock))
        FlowRow(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.xs)) {
            FilterChip(setup.control == null, { change(setup.copy(control = null)) }, { Text(stringResource(R.string.play_no_clock)) })
            setup.saved.forEach { entry ->
                FilterChip(setup.control == entry.control, { change(setup.copy(control = entry.control)) }, { Text(entry.control.name) })
            }
            FilterChip(
                selected = false,
                onClick = { change(setup.copy(builder = setup.control?.let { BuilderState.from(it) } ?: BuilderState())) },
                label = { Text(stringResource(R.string.clock_custom)) },
            )
        }
        PresetChips(setup.control) { change(setup.copy(control = it)) }
        setup.control?.let {
            Text(stringResource(R.string.play_selected_clock, it.name), Modifier.padding(Spacing.m), style = ChessAssetsType.titleM)
        }
        PrimaryButton(
            stringResource(R.string.play_start),
            { onAction(PlayAction.Start(white.trim().ifEmpty { defaultWhite }, black.trim().ifEmpty { defaultBlack })) },
            Modifier.fillMaxWidth().padding(Spacing.m),
        )
    }
}

private const val MAX_NAME = 60

@Composable
private fun NameField(value: String, label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(MAX_NAME)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.m, vertical = Spacing.xxs),
    )
}

@Composable
private fun Game(state: PlayUiState, onAction: (PlayAction) -> Unit, onSettings: () -> Unit) {
    val appearance = BoardAppearance.from(state.settings)
    val table = state.orientation == OrientationMode.TABLE
    val bottom = state.board.orientation
    val top = bottom.opposite
    val board: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier, contentAlignment = Alignment.Center) {
            ChessBoard(state.board, appearance, { onAction(PlayAction.Board(it)) })
        }
    }
    val topArea: @Composable () -> Unit = {
        // In table mode the far player gets a bar and buttons of their own, turned towards them.
        Column(if (table) Modifier.rotate(180f) else Modifier) {
            if (table && state.ending == null) Actions(state, top, onAction, null)
            PlayerBar(state, top)
        }
    }
    val bottomArea: @Composable () -> Unit = {
        PlayerBar(state, bottom)
        if (state.pendingMove) {
            Row(Modifier.fillMaxWidth(), Arrangement.Center) {
                PrimaryButton(stringResource(R.string.play_confirm_move), { onAction(PlayAction.ConfirmMove) })
                TextButton(stringResource(R.string.action_cancel), { onAction(PlayAction.CancelMove) })
            }
        }
        val ending = state.ending
        if (ending == null) {
            Actions(state, if (table) bottom else state.position.sideToMove, onAction, onSettings)
        } else {
            EndPanel(ending, onAction)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight || maxWidth >= 600.dp && maxHeight < 800.dp) {
            Row(Modifier.fillMaxSize()) {
                board(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.width(320.dp).fillMaxHeight()) {
                    topArea()
                    MoveTable(state.tree, state.current, {}, Modifier.weight(1f))
                    bottomArea()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                topArea()
                board(Modifier.weight(1f).fillMaxWidth())
                bottomArea()
                MoveStrip(state.tree, state.current, {})
            }
        }
    }
}

@Composable
private fun PlayerBar(state: PlayUiState, side: Side) {
    val balance = MaterialBalance.of(state.position)
    val set = PieceSets.byId(state.settings.board.pieceSetId)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val name = if (side == Side.WHITE) state.white else state.black
            Text(name, style = ChessAssetsType.titleM, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                balance.captured(side).forEach { type ->
                    val piece = Piece(side.opposite, type)
                    Image(painterResource(set.drawable(piece)), pieceName(piece), Modifier.size(16.dp))
                }
                val advantage = balance.advantage(side)
                if (advantage > 0) Text("+$advantage", Modifier.padding(start = Spacing.xxs), style = ChessAssetsType.bodyS)
            }
        }
        state.clock?.let { clock ->
            val active = clock.active == side && state.ending == null
            val low = clock.isLowTime(side, state.settings.clock.lowTimeThresholdMs.milliseconds)
            val colors = ChessAssetsTheme.colors
            val text = formatClock(clock[side].remaining, clock.showsTenths(side, state.settings.clock.tenthsThresholdMs.milliseconds))
            val description = stringResource(
                R.string.clock_half,
                stringResource(if (side == Side.WHITE) R.string.play_white else R.string.play_black),
                text,
            )
            Surface(
                color = when {
                    clock.flagged == side -> colors.danger
                    active && low -> colors.warning
                    active -> colors.accent
                    else -> colors.surfaceRaised
                },
                contentColor = if (clock.flagged == side || active) colors.onAccent else colors.text,
                shape = androidx.compose.material3.MaterialTheme.shapes.small,
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
            ) {
                Text(text, Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xxs), style = ChessAssetsType.titleL)
            }
        }
    }
}

/** [by] is the player these buttons act for. [onSettings] is null on the far side of table mode. */
@Composable
private fun Actions(state: PlayUiState, by: Side, onAction: (PlayAction) -> Unit, onSettings: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconButton({ onAction(PlayAction.Takeback(by)) }, enabled = state.plies > 0) {
            Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.play_takeback))
        }
        IconButton({ onAction(PlayAction.OfferDraw(by)) }) {
            Icon(Icons.Rounded.Handshake, stringResource(R.string.play_offer_draw))
        }
        IconButton({ onAction(PlayAction.Resign(by)) }) { Icon(Icons.Rounded.Flag, stringResource(R.string.play_resign)) }
        if (state.claim != null) TextButton(stringResource(R.string.play_claim_draw), { onAction(PlayAction.ClaimDraw) })
        val clock = state.clock
        if (clock != null && (clock.running || clock.paused)) {
            IconButton({ onAction(PlayAction.PauseResume) }) {
                if (clock.running) {
                    Icon(Icons.Rounded.Pause, stringResource(R.string.clock_pause))
                } else {
                    Icon(Icons.Rounded.PlayArrow, stringResource(R.string.clock_resume))
                }
            }
        }
        if (onSettings != null) {
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.ScreenRotation, stringResource(R.string.play_orientation)) }
                DropdownMenu(menu, { menu = false }) {
                    OrientationMode.entries.forEach { mode ->
                        DropdownMenuItem({ Text(stringResource(mode.label())) }, {
                            menu = false
                            onAction(PlayAction.Orient(mode))
                        })
                    }
                }
            }
            IconButton(onSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.home_settings)) }
        }
    }
}

private fun Ending.reason(): Int = when (win) {
    WinReason.CHECKMATE -> R.string.play_reason_checkmate
    WinReason.RESIGNATION -> R.string.play_reason_resignation
    WinReason.TIMEOUT -> R.string.play_reason_timeout
    WinReason.FORFEIT -> R.string.play_reason_forfeit
    null -> when (draw) {
        DrawReason.STALEMATE -> R.string.play_reason_stalemate
        DrawReason.INSUFFICIENT_MATERIAL -> R.string.play_reason_material
        DrawReason.THREEFOLD -> R.string.play_reason_threefold
        DrawReason.FIVEFOLD -> R.string.play_reason_fivefold
        DrawReason.FIFTY_MOVES -> R.string.play_reason_fifty
        DrawReason.SEVENTY_FIVE_MOVES -> R.string.play_reason_seventy_five
        DrawReason.AGREEMENT, null -> R.string.play_reason_agreement
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EndPanel(ending: Ending, onAction: (PlayAction) -> Unit) {
    val result = when (ending.winner) {
        Side.WHITE -> R.string.play_white_wins
        Side.BLACK -> R.string.play_black_wins
        null -> R.string.play_draw
    }
    Column(Modifier.fillMaxWidth().padding(Spacing.xs), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(result), style = ChessAssetsType.titleM)
        Text(stringResource(ending.reason()), color = ChessAssetsTheme.colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            PrimaryButton(stringResource(R.string.play_analyse), { onAction(PlayAction.Analyse) })
            SecondaryButton(stringResource(R.string.play_rematch), { onAction(PlayAction.Rematch) })
            SecondaryButton(stringResource(R.string.play_share), { onAction(PlayAction.Share) })
        }
    }
}

@Composable
private fun Dialog(state: PlayUiState, onAction: (PlayAction) -> Unit) {
    val dialog = state.dialog ?: return
    val white = stringResource(R.string.play_white)
    val black = stringResource(R.string.play_black)
    // The offer and the takeback are answered by the opponent of the player who asked.
    val reader = if (dialog is PlayDialog.Resign) dialog.by else dialog.by.opposite
    val name = if (reader == Side.WHITE) white else black
    val (title, confirm) = when (dialog) {
        is PlayDialog.Resign -> R.string.play_resign_title to R.string.play_resign
        is PlayDialog.DrawOffer -> R.string.play_draw_title to R.string.play_accept
        is PlayDialog.Takeback -> R.string.play_takeback_title to R.string.play_accept
    }
    val rotate = state.orientation == OrientationMode.TABLE && reader != state.bottom
    AlertDialog(
        onDismissRequest = { onAction(PlayAction.Dismiss) },
        modifier = if (rotate) Modifier.rotate(180f) else Modifier,
        title = { Text(stringResource(title, name)) },
        confirmButton = { TextButton(stringResource(confirm), { onAction(PlayAction.Accept) }) },
        dismissButton = { TextButton(stringResource(R.string.action_cancel), { onAction(PlayAction.Dismiss) }) },
    )
}
