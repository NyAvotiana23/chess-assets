package io.github.nyavotiana23.chessassets.feature.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

fun NavGraphBuilder.settingsGraph(navController: NavController) {
    composable<SettingsRoute> {
        SettingsScreenRoute(onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToSettings() = navigate(SettingsRoute)
