package io.github.nyavotiana23.chessassets.feature.bot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.feature.analysis.navigateToAnalysis
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import io.github.nyavotiana23.chessassets.ui.game.ClockEffects
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** A new game from [fen] (null: the initial position), or the unfinished library game [gameId]. */
@Serializable
data class BotRoute(val fen: String? = null, val gameId: String? = null)

fun NavGraphBuilder.botGraph(navController: NavController) {
    composable<BotRoute> {
        val viewModel: BotViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val declined = stringResource(R.string.bot_draw_declined)
        val feedback = rememberBoardFeedback()
        val settings by rememberUpdatedState(LocalAppSettings.current)
        LaunchedEffect(viewModel) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    is BotEffect.Feedback -> feedback.play(effect.event, settings)
                    // Not awaited: sounds must not queue behind the snackbar.
                    BotEffect.DrawDeclined -> launch { snackbar.showSnackbar(declined) }
                }
            }
        }
        ClockEffects(
            running = state.clock?.running == true,
            keepScreenOn = state.started && state.outcome == null && settings.keepScreenOn,
            onTick = { viewModel.onAction(BotAction.Tick) },
            onBackground = { viewModel.onAction(BotAction.Background) },
        )
        BotScreen(
            state = state,
            board = viewModel.board,
            onAction = viewModel::onAction,
            snackbar = snackbar,
            onBack = { navController.popBackStack() },
            onSettings = { navController.navigateToSettings() },
            onAnalyse = { navController.navigateToAnalysis(gameId = it) },
        )
    }
}

fun NavController.navigateToBot(fen: String? = null, gameId: String? = null) = navigate(BotRoute(fen, gameId))
