package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

@Serializable
data object TournamentRoute

@Serializable
data class TournamentDetailRoute(val id: String)

fun NavGraphBuilder.tournamentGraph(navController: NavController) {
    composable<TournamentRoute> {
        PlaceholderScreen(stringResource(R.string.home_tournament), onBack = { navController.popBackStack() })
    }
    composable<TournamentDetailRoute> {
        PlaceholderScreen(stringResource(R.string.home_tournament), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToTournament() = navigate(TournamentRoute)

fun NavController.navigateToTournamentDetail(id: String) = navigate(TournamentDetailRoute(id))
