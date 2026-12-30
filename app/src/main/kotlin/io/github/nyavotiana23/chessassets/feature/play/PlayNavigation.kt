package io.github.nyavotiana23.chessassets.feature.play

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

/** [fen] null starts from the initial position. */
@Serializable
data class PlayRoute(val fen: String? = null)

fun NavGraphBuilder.playGraph(navController: NavController) {
    composable<PlayRoute> {
        PlaceholderScreen(stringResource(R.string.home_play), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToPlay(fen: String? = null) = navigate(PlayRoute(fen))
