package io.github.nyavotiana23.chessassets.feature.openings

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

@Serializable
data object OpeningsRoute

fun NavGraphBuilder.openingsGraph(navController: NavController) {
    composable<OpeningsRoute> {
        PlaceholderScreen(stringResource(R.string.home_openings), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToOpenings() = navigate(OpeningsRoute)
