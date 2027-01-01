package io.github.nyavotiana23.chessassets.feature.openings

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.feature.analysis.navigateToAnalysis
import io.github.nyavotiana23.chessassets.feature.bot.navigateToBot
import io.github.nyavotiana23.chessassets.feature.play.navigateToPlay
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import kotlinx.serialization.Serializable

@Serializable
data object OpeningsRoute

/** The explorer on the line of [pgn], else on [fen], else on the start position. */
@Serializable
data class ExplorerRoute(val pgn: String? = null, val fen: String? = null, val label: String? = null)

fun NavGraphBuilder.openingsGraph(navController: NavController) {
    composable<OpeningsRoute> {
        val viewModel: OpeningsViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        OpeningsScreen(
            state,
            viewModel::onAction,
            onOpen = { navController.navigate(ExplorerRoute(it.pgn, it.fen, it.label)) },
            onBack = { navController.popBackStack() },
        )
    }
    composable<ExplorerRoute> {
        val viewModel: ExplorerViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val feedback = rememberBoardFeedback()
        val settings = LocalAppSettings.current
        LaunchedEffect(viewModel, settings) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    is ExplorerEffect.Sound -> feedback.play(effect.event, settings)
                }
            }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAction(ExplorerAction.Visible(false)) }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onAction(ExplorerAction.Visible(true)) }
        val links = ExplorerLinks(
            analyse = {
                val pgn = viewModel.pgn()
                navController.navigateToAnalysis(fen = state.board.position.fen.takeIf { pgn == null }, pgn = pgn)
            },
            bot = { navController.navigateToBot(state.board.position.fen) },
            play = { navController.navigateToPlay(state.board.position.fen) },
            settings = { navController.navigateToSettings() },
        )
        ExplorerScreen(state, viewModel::onAction, links, onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToOpenings() = navigate(OpeningsRoute)
