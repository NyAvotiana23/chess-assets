package io.github.nyavotiana23.chessassets.feature.analysis

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.feature.bot.navigateToBot
import io.github.nyavotiana23.chessassets.feature.editor.navigateToEditor
import io.github.nyavotiana23.chessassets.feature.play.navigateToPlay
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import io.github.nyavotiana23.chessassets.feature.sync.navigateToSync
import kotlinx.serialization.Serializable

/** At most one of the three is set; none starts an empty analysis. */
@Serializable
data class AnalysisRoute(val fen: String? = null, val pgn: String? = null, val gameId: String? = null)

fun NavGraphBuilder.analysisGraph(navController: NavController) {
    composable<AnalysisRoute> {
        val viewModel: AnalysisViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val resources = LocalResources.current
        LaunchedEffect(viewModel) {
            viewModel.messages.collect { message ->
                val text = when (message) {
                    AnalysisMessage.INVALID_PGN -> R.string.analysis_invalid_pgn
                    AnalysisMessage.INVALID_FEN -> R.string.analysis_invalid_fen
                    AnalysisMessage.ILLEGAL_FEN -> R.string.analysis_illegal_fen
                    AnalysisMessage.ENGINE_ERROR -> R.string.analysis_engine_error
                    AnalysisMessage.SAVED -> R.string.analysis_saved
                    AnalysisMessage.FILE_ERROR -> R.string.analysis_file_error
                }
                snackbar.showSnackbar(resources.getString(text))
            }
        }
        LifecycleResumeEffect(viewModel) {
            viewModel.onAction(AnalysisAction.Resume)
            onPauseOrDispose { viewModel.onAction(AnalysisAction.Pause) }
        }
        AnalysisScreen(
            state = state,
            board = viewModel.board,
            onAction = viewModel::onAction,
            exportPgn = viewModel::exportPgn,
            snackbar = snackbar,
            onBack = { navController.popBackStack() },
            onEdit = { navController.navigateToEditor(it) },
            onPlayBot = { navController.navigateToBot(it) },
            onPlayLocal = { navController.navigateToPlay(it) },
            onSettings = { navController.navigateToSettings() },
            onSend = { navController.navigateToSync(pgn = it) },
        )
    }
}

fun NavController.navigateToAnalysis(fen: String? = null, pgn: String? = null, gameId: String? = null) =
    navigate(AnalysisRoute(fen, pgn, gameId))
