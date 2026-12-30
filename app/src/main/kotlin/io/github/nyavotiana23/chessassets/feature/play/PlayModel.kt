package io.github.nyavotiana23.chessassets.feature.play

import io.github.nyavotiana23.chessassets.core.chess.DrawReason
import io.github.nyavotiana23.chessassets.core.chess.GameOutcome
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.NodeId
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.WinReason
import io.github.nyavotiana23.chessassets.core.clock.ClockState
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.OrientationMode
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.clock.BuilderState
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.BoardUiState
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import kotlinx.serialization.Serializable

/** How a game ended; [winner] null is a draw. */
@Serializable
data class Ending(val winner: Side? = null, val win: WinReason? = null, val draw: DrawReason? = null) {
    val result: GameResult
        get() = when (winner) {
            Side.WHITE -> GameResult.WHITE_WINS
            Side.BLACK -> GameResult.BLACK_WINS
            null -> GameResult.DRAW
        }

    companion object {
        fun of(outcome: GameOutcome): Ending = when (outcome) {
            is GameOutcome.Win -> Ending(winner = outcome.winner, win = outcome.reason)
            is GameOutcome.Draw -> Ending(draw = outcome.reason)
        }
    }
}

/** A question one player has to answer; [by] is who asked. */
sealed interface PlayDialog {
    val by: Side

    data class Resign(override val by: Side) : PlayDialog

    data class DrawOffer(override val by: Side) : PlayDialog

    data class Takeback(override val by: Side) : PlayDialog
}

data class SetupState(
    val orientation: OrientationMode = OrientationMode.FIXED_WHITE,
    val control: TimeControl? = null,
    /** Not null while a custom time control is being built. */
    val builder: BuilderState? = null,
    val saved: List<SavedTimeControl> = emptyList(),
    val invalidFen: Boolean = false,
)

data class PlayUiState(
    val started: Boolean = false,
    val setup: SetupState = SetupState(),
    val board: BoardUiState = BoardUiState(),
    val tree: GameTree = GameTree.start(),
    val current: NodeId = NodeId(0),
    val position: Position = Position.START,
    val white: String = "",
    val black: String = "",
    val orientation: OrientationMode = OrientationMode.FIXED_WHITE,
    /** The player sitting at the bottom edge of the screen. */
    val bottom: Side = Side.WHITE,
    val clock: ClockState? = null,
    val ending: Ending? = null,
    val claim: DrawReason? = null,
    val dialog: PlayDialog? = null,
    /** A move waits for confirmation. */
    val pendingMove: Boolean = false,
    val settings: AppSettings = AppSettings(),
) {
    val plies: Int get() = tree.pathTo(current).size - 1
}

sealed interface PlayAction {
    data class ChangeSetup(val setup: SetupState) : PlayAction

    data class Start(val white: String, val black: String) : PlayAction

    data class Board(val intent: BoardIntent) : PlayAction

    data object ConfirmMove : PlayAction

    data object CancelMove : PlayAction

    data class Takeback(val by: Side) : PlayAction

    data class Resign(val by: Side) : PlayAction

    data class OfferDraw(val by: Side) : PlayAction

    data object ClaimDraw : PlayAction

    data object Accept : PlayAction

    data object Dismiss : PlayAction

    data object Tick : PlayAction

    data object PauseResume : PlayAction

    data object Background : PlayAction

    data class Orient(val mode: OrientationMode) : PlayAction

    data object Rematch : PlayAction

    data object Share : PlayAction

    data object Analyse : PlayAction
}

sealed interface PlayEffect {
    data class Feedback(val event: FeedbackEvent) : PlayEffect

    data class Analyse(val gameId: String) : PlayEffect

    data class Share(val pgn: String) : PlayEffect
}

/** What survives process death. */
@Serializable
data class PlaySave(
    val pgn: String,
    val white: String,
    val black: String,
    val orientation: OrientationMode,
    val bottom: Side,
    val gameId: String,
    val createdAt: Long,
    val control: TimeControl? = null,
    val clock: ClockState? = null,
    /** The clock before each ply, to take moves back. */
    val clockHistory: List<ClockState> = emptyList(),
    val ending: Ending? = null,
)
