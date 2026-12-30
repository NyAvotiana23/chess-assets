package io.github.nyavotiana23.chessassets.feature.bot

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

/** [fen] null starts from the initial position. */
@Serializable
data class BotRoute(val fen: String? = null)

fun NavGraphBuilder.botGraph(navController: NavController) {
    composable<BotRoute> {
        PlaceholderScreen(stringResource(R.string.home_bot), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToBot(fen: String? = null) = navigate(BotRoute(fen))
