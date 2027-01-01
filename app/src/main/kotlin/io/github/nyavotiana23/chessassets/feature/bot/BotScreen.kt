package io.github.nyavotiana23.chessassets.feature.bot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.analysis.BoardLayout
import io.github.nyavotiana23.chessassets.feature.analysis.shareText
import io.github.nyavotiana23.chessassets.feature.clock.BuilderState
import io.github.nyavotiana23.chessassets.feature.clock.GameClockPicker
import io.github.nyavotiana23.chessassets.feature.clock.TimeControlBuilderScreen
import io.github.nyavotiana23.chessassets.feature.settings.QuickSettingsButton
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.BoardInteraction
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.MoveStrip
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PhotoBanner
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.SegmentedControl
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import io.github.nyavotiana23.chessassets.ui.game.PlayerBar
import io.github.nyavotiana23.chessassets.ui.game.reasonText
import io.github.nyavotiana23.chessassets.ui.game.title

@Composable
fun BotScreen(
    state: BotUiState,
    board: BoardController,
    onAction: (BotAction) -> Unit,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onAnalyse: (gameId: String) -> Unit,
) {
    val builder = state.setup.builder
    if (!state.started && builder != null) {
        TimeControlBuilderScreen(
            builder,
            onChange = { onAction(BotAction.ChangeSetup(state.setup.copy(builder = it))) },
            onClose = { onAction(BotAction.ChangeSetup(state.setup.copy(builder = null))) },
            onUse = { onAction(BotAction.ChangeSetup(state.setup.copy(builder = null, control = it))) },
        )
        return
    }
    ScreenScaffold(stringResource(R.string.bot_title), onBack, actions = { QuickSettingsButton(onSettings) }) {
        if (state.started) {
            Game(state, board, onAction, onAnalyse, Modifier.weight(1f))
        } else {
            Setup(state.setup, onAction, Modifier.weight(1f))
        }
        SnackbarHost(snackbar)
    }
}

private val BannerHeight = 168.dp

@Composable
private fun Setup(setup: BotSetup, onAction: (BotAction) -> Unit, modifier: Modifier) {
    val you = stringResource(R.string.bot_you)
    val change = { changed: BotSetup -> onAction(BotAction.ChangeSetup(changed)) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.l)) {
        PhotoBanner(R.drawable.photo_bot_wide, BannerHeight, Modifier.padding(bottom = Spacing.xs))
        SectionHeader(stringResource(R.string.bot_colour))
        SegmentedControl(
            options = ColorChoice.entries,
            selected = setup.color,
            label = {
                stringResource(
                    when (it) {
                        ColorChoice.WHITE -> R.string.play_white
                        ColorChoice.BLACK -> R.string.play_black
                        ColorChoice.RANDOM -> R.string.bot_random
                    },
                )
            },
            onSelect = { change(setup.copy(color = it)) },
            modifier = Modifier.padding(horizontal = Spacing.m),
        )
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
        { onAction(BotAction.Start(you)) },
        Modifier.fillMaxWidth().padding(Spacing.m),
    )
}

@Composable
private fun Game(
    state: BotUiState,
    board: BoardController,
    onAction: (BotAction) -> Unit,
    onAnalyse: (String) -> Unit,
    modifier: Modifier,
) {
    var confirmResign by rememberSaveable { mutableStateOf(false) }
    val userTurn = board.position.sideToMove == state.userSide
    val playing = state.outcome == null
    BoardLayout(
        modifier,
        board = { boardModifier ->
            PlayerBar(state, board, state.orientation.opposite)
            BotBoard(board, state.userSide, state.orientation, state.playable, onAction, boardModifier.fillMaxWidth())
            PlayerBar(state, board, state.orientation)
        },
        panel = {
            MoveStrip(board.tree, board.currentId, onSelect = {})
            if (board.pending != null) {
                Row(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.s)) {
                    PrimaryButton(stringResource(R.string.play_confirm_move), { onAction(BotAction.Confirm) })
                    SecondaryButton(stringResource(R.string.action_cancel), { onAction(BotAction.Cancel) })
                }
            }
            if (state.engineError) {
                Text(
                    stringResource(R.string.bot_engine_error),
                    Modifier.padding(horizontal = Spacing.m),
                    ChessAssetsTheme.colors.danger,
                )
                SecondaryButton(stringResource(R.string.bot_retry), { onAction(BotAction.Retry) }, Modifier.padding(Spacing.m))
            }
            if (playing && userTurn && Rules.claimableDraw(board.history) != null) {
                SecondaryButton(stringResource(R.string.play_claim_draw), { onAction(BotAction.ClaimDraw) }, Modifier.padding(Spacing.m))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                IconButton({ onAction(BotAction.Takeback) }, enabled = state.playable && board.userHasMoved(state.userSide)) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.play_takeback))
                }
                IconButton({ onAction(BotAction.OfferDraw) }, enabled = state.playable && userTurn && !state.offeringDraw) {
                    Icon(Icons.Rounded.Handshake, stringResource(R.string.play_offer_draw))
                }
                IconButton({ confirmResign = true }, enabled = playing) {
                    Icon(Icons.Rounded.Flag, stringResource(R.string.play_resign))
                }
                IconButton({ onAction(BotAction.Flip) }) { Icon(Icons.Rounded.SwapVert, stringResource(R.string.bot_flip)) }
                if (playing && state.clock != null) {
                    IconButton({ onAction(BotAction.PauseResume) }) {
                        if (state.paused) {
                            Icon(Icons.Rounded.PlayArrow, stringResource(R.string.clock_resume))
                        } else {
                            Icon(Icons.Rounded.Pause, stringResource(R.string.clock_pause))
                        }
                    }
                }
            }
            if (!playing) {
                EndActions(state, board, onAction, onAnalyse)
            }
        },
    )

    if (confirmResign) {
        AlertDialog(
            onDismissRequest = { confirmResign = false },
            title = { Text(stringResource(R.string.bot_resign_question)) },
            confirmButton = {
                TextButton(stringResource(R.string.play_resign), {
                    confirmResign = false
                    onAction(BotAction.Resign)
                })
            },
            dismissButton = { TextButton(stringResource(R.string.action_cancel), { confirmResign = false }) },
        )
    }
    if (state.showEnd && state.outcome != null) EndSheet(state, board, onAction, onAnalyse)
}

@Composable
private fun BotBoard(
    board: BoardController,
    userSide: Side,
    orientation: Side,
    playing: Boolean,
    onAction: (BotAction) -> Unit,
    modifier: Modifier,
) {
    val canMove = playing && (board.position.sideToMove == userSide || board.premoveSide != null)
    val interaction = when {
        !canMove -> BoardInteraction.NONE
        userSide == Side.WHITE -> BoardInteraction.WHITE
        else -> BoardInteraction.BLACK
    }
    // No arrows and no evaluation: the bot screen gives no hints (PRD F8.6).
    ChessBoard(
        board.boardState(orientation, interaction),
        BoardAppearance.from(LocalAppSettings.current),
        { intent: BoardIntent -> onAction(BotAction.Board(intent)) },
        modifier,
    )
}

@Composable
private fun PlayerBar(state: BotUiState, board: BoardController, side: Side) {
    val bot = side != state.userSide
    PlayerBar(
        if (bot) BotViewModel.BOT_NAME else state.playerName,
        side,
        board.position,
        state.clock,
        over = state.outcome != null,
        status = stringResource(R.string.bot_thinking).takeIf { bot && (state.thinking || state.offeringDraw) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EndSheet(state: BotUiState, board: BoardController, onAction: (BotAction) -> Unit, onAnalyse: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = { onAction(BotAction.DismissEnd) }) {
        EndActions(state, board, onAction, onAnalyse)
    }
}

@Composable
private fun EndActions(state: BotUiState, board: BoardController, onAction: (BotAction) -> Unit, onAnalyse: (String) -> Unit) {
    val context = LocalContext.current
    val outcome = state.outcome ?: return
    Column(Modifier.fillMaxWidth().padding(Spacing.m), Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(outcome.title), style = ChessAssetsType.titleM)
        Text(stringResource(outcome.reasonText), color = ChessAssetsTheme.colors.textMuted)
        PrimaryButton(
            stringResource(R.string.play_analyse),
            { onAnalyse(state.gameId) },
            Modifier.fillMaxWidth(),
            enabled = board.uciMoves.isNotEmpty(),
        )
        SecondaryButton(stringResource(R.string.play_rematch), { onAction(BotAction.Rematch) }, Modifier.fillMaxWidth())
        SecondaryButton(
            stringResource(R.string.play_share),
            { context.shareText(state.pgn(board.tree)) },
            Modifier.fillMaxWidth(),
        )
    }
}
