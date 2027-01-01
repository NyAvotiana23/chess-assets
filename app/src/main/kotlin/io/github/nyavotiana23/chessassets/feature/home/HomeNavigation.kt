package io.github.nyavotiana23.chessassets.feature.home

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.feature.analysis.AnalysisRoute
import io.github.nyavotiana23.chessassets.feature.bot.BotRoute
import io.github.nyavotiana23.chessassets.feature.bot.navigateToBot
import io.github.nyavotiana23.chessassets.feature.clock.ClockRoute
import io.github.nyavotiana23.chessassets.feature.editor.EditorRoute
import io.github.nyavotiana23.chessassets.feature.library.LibraryRoute
import io.github.nyavotiana23.chessassets.feature.manual.ManualRoute
import io.github.nyavotiana23.chessassets.feature.openings.OpeningsRoute
import io.github.nyavotiana23.chessassets.feature.play.PlayRoute
import io.github.nyavotiana23.chessassets.feature.play.navigateToPlay
import io.github.nyavotiana23.chessassets.feature.settings.SettingsRoute
import io.github.nyavotiana23.chessassets.feature.tournament.TournamentRoute
import io.github.nyavotiana23.chessassets.feature.tournament.navigateToTournamentDetail
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

val HomeDestination.route: Any
    get() = when (this) {
        HomeDestination.CLOCK -> ClockRoute()
        HomeDestination.TOURNAMENT -> TournamentRoute
        HomeDestination.PLAY -> PlayRoute()
        HomeDestination.BOT -> BotRoute()
        HomeDestination.ANALYSIS -> AnalysisRoute()
        HomeDestination.OPENINGS -> OpeningsRoute
        HomeDestination.MANUAL -> ManualRoute
        HomeDestination.LIBRARY -> LibraryRoute
        HomeDestination.EDITOR -> EditorRoute()
        HomeDestination.SETTINGS -> SettingsRoute
    }

fun NavGraphBuilder.homeGraph(navController: NavController) {
    composable<HomeRoute> {
        HomeScreen(
            continueRow = {
                ContinueRows(
                    onTournament = navController::navigateToTournamentDetail,
                    onGame = { game ->
                        if (game.source == GameSource.BOT) {
                            navController.navigateToBot(gameId = game.id.value)
                        } else {
                            navController.navigateToPlay(gameId = game.id.value)
                        }
                    },
                )
            },
            onOpen = { navController.navigate(it.route) },
        )
    }
}
