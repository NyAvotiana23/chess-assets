package io.github.nyavotiana23.chessassets.feature.play

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.feature.analysis.navigateToAnalysis
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import kotlinx.serialization.Serializable

/** A new game from [fen] (null: the initial position), or the unfinished library game [gameId]. */
@Serializable
data class PlayRoute(val fen: String? = null, val gameId: String? = null)

fun NavGraphBuilder.playGraph(navController: NavController) {
    composable<PlayRoute> {
        PlayScreenRoute(
            onBack = { navController.popBackStack() },
            onAnalyse = { navController.navigateToAnalysis(gameId = it) },
            onSettings = { navController.navigateToSettings() },
        )
    }
}

fun NavController.navigateToPlay(fen: String? = null, gameId: String? = null) = navigate(PlayRoute(fen, gameId))
