package io.github.nyavotiana23.chessassets.feature.library

import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.feature.analysis.navigateToAnalysis
import io.github.nyavotiana23.chessassets.feature.sync.navigateToSync
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

fun NavGraphBuilder.libraryGraph(navController: NavController) {
    composable<LibraryRoute> {
        val viewModel: LibraryViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LibraryScreen(
            state = state,
            onAction = viewModel::onAction,
            onBack = { navController.popBackStack() },
            onOpen = { navController.navigateToAnalysis(gameId = it) },
            onAnalysis = { navController.navigateToAnalysis() },
            onSend = { navController.navigateToSync(pgn = it) },
        )
    }
}

fun NavController.navigateToLibrary() = navigate(LibraryRoute)
