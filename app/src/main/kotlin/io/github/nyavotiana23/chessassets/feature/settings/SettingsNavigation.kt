package io.github.nyavotiana23.chessassets.feature.settings

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

fun NavGraphBuilder.settingsGraph(navController: NavController) {
    composable<SettingsRoute> {
        PlaceholderScreen(stringResource(R.string.home_settings), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToSettings() = navigate(SettingsRoute)
