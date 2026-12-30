package io.github.nyavotiana23.chessassets.feature.home

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.feature.analysis.navigateToAnalysis
import io.github.nyavotiana23.chessassets.feature.bot.navigateToBot
import io.github.nyavotiana23.chessassets.feature.clock.navigateToClock
import io.github.nyavotiana23.chessassets.feature.editor.navigateToEditor
import io.github.nyavotiana23.chessassets.feature.library.navigateToLibrary
import io.github.nyavotiana23.chessassets.feature.manual.navigateToManual
import io.github.nyavotiana23.chessassets.feature.openings.navigateToOpenings
import io.github.nyavotiana23.chessassets.feature.play.navigateToPlay
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import io.github.nyavotiana23.chessassets.feature.tournament.ContinueTournamentRow
import io.github.nyavotiana23.chessassets.feature.tournament.navigateToTournament
import io.github.nyavotiana23.chessassets.feature.tournament.navigateToTournamentDetail
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeGraph(navController: NavController) {
    composable<HomeRoute> {
        HomeScreen(
            continueRow = { ContinueTournamentRow(onOpen = { navController.navigateToTournamentDetail(it) }) },
            onOpen = { destination ->
                when (destination) {
                    HomeDestination.CLOCK -> navController.navigateToClock()
                    HomeDestination.TOURNAMENT -> navController.navigateToTournament()
                    HomeDestination.PLAY -> navController.navigateToPlay()
                    HomeDestination.BOT -> navController.navigateToBot()
                    HomeDestination.ANALYSIS -> navController.navigateToAnalysis()
                    HomeDestination.OPENINGS -> navController.navigateToOpenings()
                    HomeDestination.MANUAL -> navController.navigateToManual()
                    HomeDestination.LIBRARY -> navController.navigateToLibrary()
                    HomeDestination.EDITOR -> navController.navigateToEditor()
                    HomeDestination.SETTINGS -> navController.navigateToSettings()
                }
            },
        )
    }
}
