package io.github.nyavotiana23.chessassets.feature.bot

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.GameOutcome
import io.github.nyavotiana23.chessassets.core.chess.NodeId
import io.github.nyavotiana23.chessassets.core.chess.Piece
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.analysis.BoardLayout
import io.github.nyavotiana23.chessassets.feature.analysis.shareText
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.BoardAppearance
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.BoardInteraction
import io.github.nyavotiana23.chessassets.ui.board.ChessBoard
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import io.github.nyavotiana23.chessassets.ui.board.MaterialBalance
import io.github.nyavotiana23.chessassets.ui.board.MoveStrip
import io.github.nyavotiana23.chessassets.ui.board.PieceSets
import io.github.nyavotiana23.chessassets.ui.board.moveEvent
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PrimaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SecondaryButton
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.SegmentedControl
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.TextButton
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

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
    ScreenScaffold(stringResource(R.string.bot_title), onBack) {
        if (state.started) {
            Game(state, board, onAction, onSettings, onAnalyse, Modifier.weight(1f))
        } else {
            Setup(state.controls, onAction, Modifier.weight(1f))
        }
        SnackbarHost(snackbar)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Setup(controls: List<TimeControl>, onAction: (BotAction) -> Unit, modifier: Modifier) {
    var color by rememberSaveable { mutableStateOf(ColorChoice.WHITE) }
    // Index in [controls]; -1 = no clock.
    var control by rememberSaveable { mutableIntStateOf(-1) }
    val you = stringResource(R.string.bot_you)
    Column(modifier.verticalScroll(rememberScrollState()).padding(Spacing.m), Arrangement.spacedBy(Spacing.s)) {
        SectionHeader(stringResource(R.string.bot_colour))
        SegmentedControl(
            options = ColorChoice.entries,
            selected = color,
            label = {
                stringResource(
                    when (it) {
                        ColorChoice.WHITE -> R.string.bot_white
                        ColorChoice.BLACK -> R.string.bot_black
                        ColorChoice.RANDOM -> R.string.bot_random
                    },
                )
            },
            onSelect = { color = it },
        )
        SectionHeader(stringResource(R.string.bot_clock))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FilterChip(control == -1, { control = -1 }, { Text(stringResource(R.string.bot_no_clock)) })
            controls.forEachIndexed { index, item ->
                FilterChip(control == index, { control = index }, { Text(item.name) })
            }
        }
        PrimaryButton(
            stringResource(R.string.bot_start),
            { onAction(BotAction.Start(color, controls.getOrNull(control), you)) },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Game(
    state: BotUiState,
    board: BoardController,
    onAction: (BotAction) -> Unit,
    onSettings: () -> Unit,
    onAnalyse: (String) -> Unit,
    modifier: Modifier,
) {
    var confirmResign by rememberSaveable { mutableStateOf(false) }
    val running = state.clock?.running == true
    LaunchedEffect(running) {
        while (running) withFrameNanos { onAction(BotAction.Tick) }
    }
    LifecycleStartEffect(Unit) { onStopOrDispose { onAction(BotAction.SaveClock) } }
    Sounds(board, state.outcome != null)

    val userTurn = board.position.sideToMove == state.userSide
    val playing = state.outcome == null
    BoardLayout(
        modifier,
        board = { boardModifier ->
            PlayerBar(state, board, state.orientation.opposite)
            BotBoard(board, state.userSide, state.orientation, playing, onAction, boardModifier.fillMaxWidth())
            PlayerBar(state, board, state.orientation)
        },
        panel = {
            MoveStrip(board.tree, board.currentId, onSelect = {})
            if (board.pending != null) {
                Row(Modifier.padding(horizontal = Spacing.m), Arrangement.spacedBy(Spacing.s)) {
                    PrimaryButton(stringResource(R.string.bot_confirm_move), { onAction(BotAction.Confirm) })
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
                SecondaryButton(stringResource(R.string.bot_claim_draw), { onAction(BotAction.ClaimDraw) }, Modifier.padding(Spacing.m))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                IconButton({ onAction(BotAction.Takeback) }, enabled = playing && board.userHasMoved(state.userSide)) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.bot_takeback))
                }
                IconButton({ onAction(BotAction.OfferDraw) }, enabled = playing && userTurn && !state.offeringDraw) {
                    Icon(Icons.Rounded.Handshake, stringResource(R.string.bot_offer_draw))
                }
                IconButton({ confirmResign = true }, enabled = playing) {
                    Icon(Icons.Rounded.Flag, stringResource(R.string.bot_resign))
                }
                IconButton({ onAction(BotAction.Flip) }) { Icon(Icons.Rounded.SwapVert, stringResource(R.string.bot_flip)) }
                IconButton(onSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.home_settings)) }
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
                TextButton(stringResource(R.string.bot_resign), {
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
private fun Sounds(board: BoardController, over: Boolean) {
    val feedback = rememberBoardFeedback()
    val settings = LocalAppSettings.current
    val previous = remember { arrayOf<NodeId>(board.currentId) }
    LaunchedEffect(board.currentId) {
        val node = board.node
        val move = node.move
        if (move != null && node.parent == previous[0]) {
            feedback.play(moveEvent(board.tree.node(previous[0]).position, move, node.position), settings)
        }
        previous[0] = node.id
    }
    // Not on a restored or reopened finished game.
    val wasOver = remember { booleanArrayOf(over) }
    LaunchedEffect(over) {
        if (over && !wasOver[0]) feedback.play(FeedbackEvent.GAME_END, settings)
        wasOver[0] = over
    }
}

@Composable
private fun PlayerBar(state: BotUiState, board: BoardController, side: Side) {
    val bot = side != state.userSide
    val balance = MaterialBalance.of(board.position)
    val pieceSet = PieceSets.byId(LocalAppSettings.current.board.pieceSetId)
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget).padding(horizontal = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(if (bot) BotViewModel.BOT_NAME else state.playerName, style = ChessAssetsType.titleM)
                if (bot && (state.thinking || state.offeringDraw)) {
                    Text(
                        stringResource(R.string.bot_thinking),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        ChessAssetsTheme.colors.textMuted,
                        style = ChessAssetsType.label,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                balance.captured(side).forEach {
                    Image(painterResource(pieceSet.drawable(Piece(side.opposite, it))), null, Modifier.size(Spacing.m))
                }
                if (balance.advantage(side) > 0) {
                    Text("+${balance.advantage(side)}", color = ChessAssetsTheme.colors.textMuted, style = ChessAssetsType.label)
                }
            }
        }
        state.clock?.let { ClockText(it, side) }
    }
}

@Composable
private fun ClockText(clock: ClockState, side: Side) {
    val settings = LocalAppSettings.current.clock
    val remaining = clock[side].remaining
    val low = clock.isLowTime(side, settings.lowTimeThresholdMs.milliseconds)
    Text(
        formatTime(remaining, clock.showsTenths(side, settings.tenthsThresholdMs.milliseconds)),
        color = if (low) ChessAssetsTheme.colors.danger else ChessAssetsTheme.colors.text,
        style = ChessAssetsType.titleL,
    )
}

/** "1:05:00", "3:07", "0:09.4". */
internal fun formatTime(time: Duration, tenths: Boolean): String {
    // Rounded up without tenths, so 0:00 means the flag fell.
    val millis = if (tenths) time.inWholeMilliseconds else (time.inWholeMilliseconds + 999) / 1000 * 1000
    val seconds = millis / 1000
    val base = if (seconds >= 3600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
    return if (tenths) "$base.${millis / 100 % 10}" else base
}

@Composable
private fun outcomeText(outcome: GameOutcome): String = when (outcome) {
    is GameOutcome.Win -> {
        val winner = stringResource(if (outcome.winner == Side.WHITE) R.string.bot_white_wins else R.string.bot_black_wins)
        val reason = stringResource(
            when (outcome.reason) {
                WinReason.CHECKMATE -> R.string.bot_reason_checkmate
                WinReason.RESIGNATION -> R.string.bot_reason_resignation
                WinReason.TIMEOUT -> R.string.bot_reason_timeout
                WinReason.FORFEIT -> R.string.bot_reason_forfeit
            },
        )
        "$winner · $reason"
    }
    is GameOutcome.Draw -> {
        val reason = stringResource(
            when (outcome.reason) {
                DrawReason.STALEMATE -> R.string.bot_reason_stalemate
                DrawReason.INSUFFICIENT_MATERIAL -> R.string.bot_reason_insufficient
                DrawReason.THREEFOLD -> R.string.bot_reason_threefold
                DrawReason.FIVEFOLD -> R.string.bot_reason_fivefold
                DrawReason.FIFTY_MOVES -> R.string.bot_reason_fifty
                DrawReason.SEVENTY_FIVE_MOVES -> R.string.bot_reason_seventy_five
                DrawReason.AGREEMENT -> R.string.bot_reason_agreement
            },
        )
        "${stringResource(R.string.bot_draw)} · $reason"
    }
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
        Text(outcomeText(outcome), style = ChessAssetsType.titleM)
        PrimaryButton(
            stringResource(R.string.bot_analyse),
            { onAnalyse(state.gameId) },
            Modifier.fillMaxWidth(),
            enabled = board.uciMoves.isNotEmpty(),
        )
        SecondaryButton(stringResource(R.string.bot_rematch), { onAction(BotAction.Rematch) }, Modifier.fillMaxWidth())
        SecondaryButton(
            stringResource(R.string.bot_share),
            { context.shareText(state.pgn(board.tree)) },
            Modifier.fillMaxWidth(),
        )
    }
}
