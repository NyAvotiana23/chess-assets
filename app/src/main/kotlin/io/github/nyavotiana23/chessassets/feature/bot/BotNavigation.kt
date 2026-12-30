package io.github.nyavotiana23.chessassets.feature.bot

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.feature.analysis.navigateToAnalysis
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import kotlinx.serialization.Serializable

/** [fen] null starts from the initial position. */
@Serializable
data class BotRoute(val fen: String? = null)

fun NavGraphBuilder.botGraph(navController: NavController) {
    composable<BotRoute> {
        val viewModel: BotViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val declined = stringResource(R.string.bot_draw_declined)
        LaunchedEffect(viewModel) {
            viewModel.effects.collect { snackbar.showSnackbar(declined) }
        }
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

fun NavController.navigateToBot(fen: String? = null) = navigate(BotRoute(fen))
