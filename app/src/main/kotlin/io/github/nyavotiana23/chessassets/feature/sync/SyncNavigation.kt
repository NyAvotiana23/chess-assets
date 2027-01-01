package io.github.nyavotiana23.chessassets.feature.sync

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.feature.tournament.navigateToTournamentDetail
import kotlinx.serialization.Serializable

/** Shares the tournament [tournamentId] or the games of [pgn]; without either the screen joins (scan) or picks games to send. */
@Serializable
data class SyncRoute(val tournamentId: String? = null, val pgn: String? = null)

fun NavGraphBuilder.syncGraph(navController: NavController) {
    composable<SyncRoute> {
        SyncScreen(
            onBack = { navController.popBackStack() },
            onOpenTournament = navController::navigateToTournamentDetail,
        )
    }
}

fun NavController.navigateToSync(tournamentId: String? = null, pgn: String? = null) = navigate(SyncRoute(tournamentId, pgn))
