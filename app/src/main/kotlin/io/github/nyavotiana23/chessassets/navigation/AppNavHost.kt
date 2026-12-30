package io.github.nyavotiana23.chessassets.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import io.github.nyavotiana23.chessassets.feature.analysis.analysisGraph
import io.github.nyavotiana23.chessassets.feature.bot.botGraph
import io.github.nyavotiana23.chessassets.feature.clock.clockGraph
import io.github.nyavotiana23.chessassets.feature.editor.editorGraph
import io.github.nyavotiana23.chessassets.feature.home.HomeRoute
import io.github.nyavotiana23.chessassets.feature.home.homeGraph
import io.github.nyavotiana23.chessassets.feature.library.libraryGraph
import io.github.nyavotiana23.chessassets.feature.manual.manualGraph
import io.github.nyavotiana23.chessassets.feature.openings.openingsGraph
import io.github.nyavotiana23.chessassets.feature.play.playGraph
import io.github.nyavotiana23.chessassets.feature.settings.settingsGraph
import io.github.nyavotiana23.chessassets.feature.sync.syncGraph
import io.github.nyavotiana23.chessassets.feature.tournament.tournamentGraph

@Composable
fun AppNavHost(modifier: Modifier = Modifier, navController: NavHostController = rememberNavController()) {
    NavHost(navController, startDestination = HomeRoute, modifier = modifier) {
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
