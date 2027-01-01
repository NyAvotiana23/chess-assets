package io.github.nyavotiana23.chessassets.feature.editor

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
import io.github.nyavotiana23.chessassets.feature.bot.navigateToBot
import io.github.nyavotiana23.chessassets.feature.play.navigateToPlay
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import kotlinx.serialization.Serializable

/** [fen] is the position to start editing from. */
@Serializable
data class EditorRoute(val fen: String? = null)

fun NavGraphBuilder.editorGraph(navController: NavController) {
    composable<EditorRoute> {
        val viewModel: EditorViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val savedText = stringResource(R.string.editor_saved)
        LaunchedEffect(viewModel) {
            viewModel.favouriteSaved.collect { snackbar.showSnackbar(savedText) }
        }
        EditorScreen(
            state = state,
            onAction = viewModel::onAction,
            snackbar = snackbar,
            onBack = { navController.popBackStack() },
            onAnalyse = { navController.navigateToAnalysis(fen = it) },
            onPlayBot = { navController.navigateToBot(it) },
            onPlayLocal = { navController.navigateToPlay(it) },
            onSettings = { navController.navigateToSettings() },
        )
    }
}

fun NavController.navigateToEditor(fen: String? = null) = navigate(EditorRoute(fen))
