package io.github.nyavotiana23.chessassets.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.feature.analysis.analysisGraph
import io.github.nyavotiana23.chessassets.feature.bot.botGraph
import io.github.nyavotiana23.chessassets.feature.clock.ClockRoute
import io.github.nyavotiana23.chessassets.feature.clock.clockGraph
import io.github.nyavotiana23.chessassets.feature.editor.editorGraph
import io.github.nyavotiana23.chessassets.feature.home.HomeDestination
import io.github.nyavotiana23.chessassets.feature.home.HomeRoute
import io.github.nyavotiana23.chessassets.feature.home.homeGraph
import io.github.nyavotiana23.chessassets.feature.home.route
import io.github.nyavotiana23.chessassets.feature.library.libraryGraph
import io.github.nyavotiana23.chessassets.feature.manual.manualGraph
import io.github.nyavotiana23.chessassets.feature.openings.openingsGraph
import io.github.nyavotiana23.chessassets.feature.play.playGraph
import io.github.nyavotiana23.chessassets.feature.settings.settingsGraph
import io.github.nyavotiana23.chessassets.feature.sync.syncGraph
import io.github.nyavotiana23.chessassets.feature.tournament.tournamentGraph
import io.github.nyavotiana23.chessassets.ui.designsystem.isExpandedWidth

@Composable
fun AppNavHost(modifier: Modifier = Modifier, navController: NavHostController = rememberNavController()) {
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    Row(modifier) {
        // The clock is full screen in every window size (DESIGN §6).
        if (isExpandedWidth() && destination?.hasRoute<ClockRoute>() == false) FeatureRail(navController, destination)
        NavHost(navController, startDestination = HomeRoute, modifier = Modifier.weight(1f)) {
            homeGraph(navController)
            clockGraph(navController)
            tournamentGraph(navController)
            syncGraph(navController)
            playGraph(navController)
            botGraph(navController)
            analysisGraph(navController)
            openingsGraph(navController)
            manualGraph(navController)
            editorGraph(navController)
            libraryGraph(navController)
            settingsGraph(navController)
        }
    }
}

@Composable
private fun FeatureRail(navController: NavController, current: NavDestination) {
    @Composable
    fun Item(icon: ImageVector, label: Int, route: Any) = NavigationRailItem(
        selected = current.hasRoute(route::class),
        onClick = {
            navController.navigate(route) {
                // Each feature keeps its own screens, so switching does not end a game.
                popUpTo<HomeRoute> { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(stringResource(label), maxLines = 1) },
    )
    NavigationRail(Modifier.verticalScroll(rememberScrollState())) {
        Item(Icons.Outlined.Home, R.string.home_title, HomeRoute)
        HomeDestination.entries.forEach { Item(it.icon, it.label, it.route) }
    }
}
