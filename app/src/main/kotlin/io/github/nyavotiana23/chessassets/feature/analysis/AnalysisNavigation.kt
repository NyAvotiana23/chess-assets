package io.github.nyavotiana23.chessassets.feature.analysis

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

/** At most one of the three is set; none starts an empty analysis. */
@Serializable
data class AnalysisRoute(val fen: String? = null, val pgn: String? = null, val gameId: String? = null)

fun NavGraphBuilder.analysisGraph(navController: NavController) {
    composable<AnalysisRoute> {
        PlaceholderScreen(stringResource(R.string.home_analysis), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToAnalysis(fen: String? = null, pgn: String? = null, gameId: String? = null) =
    navigate(AnalysisRoute(fen, pgn, gameId))
