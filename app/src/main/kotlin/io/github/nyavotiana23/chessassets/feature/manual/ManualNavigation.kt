package io.github.nyavotiana23.chessassets.feature.manual

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

@Serializable
data object ManualRoute

fun NavGraphBuilder.manualGraph(navController: NavController) {
    composable<ManualRoute> {
        PlaceholderScreen(stringResource(R.string.home_manual), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToManual() = navigate(ManualRoute)
