package io.github.nyavotiana23.chessassets.feature

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.clock.TimeControlPresets
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.feature.analysis.AnalysisScreen
import io.github.nyavotiana23.chessassets.feature.analysis.AnalysisUiState
import io.github.nyavotiana23.chessassets.feature.bot.BotScreen
import io.github.nyavotiana23.chessassets.feature.bot.BotSetup
import io.github.nyavotiana23.chessassets.feature.bot.BotUiState
import io.github.nyavotiana23.chessassets.feature.editor.EditorScreen
import io.github.nyavotiana23.chessassets.feature.editor.EditorUiState
import io.github.nyavotiana23.chessassets.feature.library.LibraryRow
import io.github.nyavotiana23.chessassets.feature.library.LibraryScreen
import io.github.nyavotiana23.chessassets.feature.library.LibraryUiState
import io.github.nyavotiana23.chessassets.feature.play.PlayScreen
import io.github.nyavotiana23.chessassets.feature.play.PlayUiState
import io.github.nyavotiana23.chessassets.feature.play.SetupState
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each screen composes and lays out, on a phone and on a wide window. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ScreensTest {
    @get:Rule
    val rule = createComposeRule()

    private fun allScreens() {
        val shown = mutableStateOf(0)
        val game = SavedGame(GameId("1"), "1. e4 *", "A", "B", null, GameSource.BOT, createdAt = 0)
        rule.setContent {
            ChessAssetsTheme {
                when (shown.value) {
                    0 -> AnalysisScreen(
                        AnalysisUiState(engineOn = true),
                        BoardController(),
                        {},
                        { "" },
                        SnackbarHostState(),
                        {},
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                    1 -> BotScreen(BotUiState(), BoardController(), {}, SnackbarHostState(), {}, {}, {})
                    2 -> BotScreen(
                        BotUiState(started = true, userSide = Side.BLACK, playerName = "You"),
                        BoardController(),
                        {},
                        SnackbarHostState(),
                        {},
                        {},
                        {},
                    )
                    3 -> EditorScreen(EditorUiState(), {}, SnackbarHostState(), {}, {}, {}, {}, {})
                    else -> LibraryScreen(LibraryUiState(false, 1, listOf(LibraryRow(game, "Sicilian"))), {}, {}, {}, {}, {})
                }
            }
        }
        for (screen in 0..4) {
            shown.value = screen
            rule.waitForIdle()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h720dp")
    fun `phone layout`() = allScreens()

    @Test
    @Config(qualifiers = "w900dp-h600dp")
    fun `wide layout`() = allScreens()

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `the start button is in sight whatever the clock chosen`() {
        val control = TimeControlPresets.all.last().control
        val shown = mutableStateOf(0)
        rule.setContent {
            ChessAssetsTheme {
                when (shown.value) {
                    0 -> BotScreen(BotUiState(setup = BotSetup(control = control)), BoardController(), {}, SnackbarHostState(), {}, {}, {})
                    else -> PlayScreen(PlayUiState(setup = SetupState(control = control)), {}, {}, {})
                }
            }
        }
        for (screen in 0..1) {
            shown.value = screen
            rule.onNodeWithText("Start game").assertIsDisplayed()
        }
    }
}
