package io.github.nyavotiana23.chessassets.feature.play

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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.GameOutcome
import io.github.nyavotiana23.chessassets.core.model.OrientationMode
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.analysis.shareText
import io.github.nyavotiana23.chessassets.feature.clock.BuilderState
import io.github.nyavotiana23.chessassets.feature.clock.GameClockPicker
import io.github.nyavotiana23.chessassets.feature.clock.TimeControlBuilderScreen
import io.github.nyavotiana23.chessassets.feature.settings.QuickSettingsButton
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.MoveStrip
import io.github.nyavotiana23.chessassets.ui.board.MoveTable
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.InputField
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import io.github.nyavotiana23.chessassets.ui.game.ClockEffects
import io.github.nyavotiana23.chessassets.ui.game.PlayerBar
import io.github.nyavotiana23.chessassets.ui.game.reasonText
import io.github.nyavotiana23.chessassets.ui.game.title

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
                is PlayEffect.Share -> context.shareText(effect.pgn)
            }
        }
    }
    val running = state.clock?.running == true
    ClockEffects(
        running,
        keepScreenOn = state.started && state.ending == null && state.settings.keepScreenOn,
        onTick = { viewModel.onAction(PlayAction.Tick) },
        onBackground = { viewModel.onAction(PlayAction.Background) },
    )
    PlayScreen(state, viewModel::onAction, onBack, onSettings)
}

@Composable
fun PlayScreen(state: PlayUiState, onAction: (PlayAction) -> Unit, onBack: () -> Unit, onSettings: () -> Unit) {
    val builder = state.setup.builder
    when {
        !state.started && builder != null -> TimeControlBuilderScreen(
            builder,
            onChange = { onAction(PlayAction.ChangeSetup(state.setup.copy(builder = it))) },
            onClose = { onAction(PlayAction.ChangeSetup(state.setup.copy(builder = null))) },
            onUse = { onAction(PlayAction.ChangeSetup(state.setup.copy(builder = null, control = it))) },
        )
        !state.started -> ScreenScaffold(stringResource(R.string.home_play), onBack) { Setup(state.setup, onAction, Modifier.weight(1f)) }
        else -> ScreenScaffold(stringResource(R.string.home_play), onBack, actions = { QuickSettingsButton(onSettings) }) {
            Game(state, onAction)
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
private fun Setup(setup: SetupState, onAction: (PlayAction) -> Unit, modifier: Modifier) {
    var white by rememberSaveable { mutableStateOf("") }
    var black by rememberSaveable { mutableStateOf("") }
    val defaultWhite = stringResource(R.string.play_white)
    val defaultBlack = stringResource(R.string.play_black)
    val change = { changed: SetupState -> onAction(PlayAction.ChangeSetup(changed)) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.l)) {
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
        GameClockPicker(
            setup.control,
            setup.saved,
            onSelect = { change(setup.copy(control = it)) },
            onCustom = { change(setup.copy(builder = setup.control?.let(BuilderState::from) ?: BuilderState())) },
        )
    }
    // Outside the scrolling part, so that it is always in sight.
    PrimaryButton(
        stringResource(R.string.play_start),
        { onAction(PlayAction.Start(white.trim().ifEmpty { defaultWhite }, black.trim().ifEmpty { defaultBlack })) },
        Modifier.fillMaxWidth().padding(Spacing.m),
    )
}

private const val MAX_NAME = 60

@Composable
private fun NameField(value: String, label: Int, onChange: (String) -> Unit) {
    InputField(
        value,
        { onChange(it.take(MAX_NAME)) },
        stringResource(label),
        Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xxs),
    )
}

@Composable
private fun Game(state: PlayUiState, onAction: (PlayAction) -> Unit) {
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
            if (table && state.ending == null) Actions(state, top, onAction, near = false)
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
            Actions(state, if (table) bottom else state.position.sideToMove, onAction, near = true)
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
private fun PlayerBar(state: PlayUiState, side: Side) =
    PlayerBar(if (side == Side.WHITE) state.white else state.black, side, state.position, state.clock, over = state.ending != null)

/** [by] is the player these buttons act for. [near] is false on the far side of table mode, which has no orientation menu. */
@Composable
private fun Actions(state: PlayUiState, by: Side, onAction: (PlayAction) -> Unit, near: Boolean) {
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
        if (near) {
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
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EndPanel(ending: GameOutcome, onAction: (PlayAction) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(Spacing.xs), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(ending.title), style = ChessAssetsType.titleM)
        Text(stringResource(ending.reasonText), color = ChessAssetsTheme.colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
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
