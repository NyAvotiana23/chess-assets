package io.github.nyavotiana23.chessassets.feature.tournament

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.feature.clock.navigateToClock
import io.github.nyavotiana23.chessassets.feature.manual.navigateToManual
import io.github.nyavotiana23.chessassets.feature.sync.navigateToSync
import kotlinx.serialization.Serializable

@Serializable
data object TournamentRoute

@Serializable
data class TournamentDetailRoute(val id: String)

/** Creation wizard; with [editId] it edits the settings of that tournament (PRD F2.1). */
@Serializable
data class TournamentWizardRoute(val editId: String? = null)

fun NavGraphBuilder.tournamentGraph(navController: NavController) {
    composable<TournamentRoute> {
        TournamentListRoute(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onNew = { navController.navigate(TournamentWizardRoute()) },
            onOpen = { navController.navigateToTournamentDetail(it) },
        )
    }
    composable<TournamentWizardRoute> {
        WizardRoute(
            viewModel = hiltViewModel(),
            onClose = { navController.popBackStack() },
            onCreated = { id -> navController.navigate(TournamentDetailRoute(id)) { popUpTo<TournamentWizardRoute> { inclusive = true } } },
            onManual = { navController.navigateToManual() },
        )
    }
    composable<TournamentDetailRoute> {
        DetailRoute(
            viewModel = hiltViewModel(),
            onBack = { navController.popBackStack() },
            onSettings = { navController.navigate(TournamentWizardRoute(it)) },
            onClock = { json, pairing ->
                navController.navigateToClock(json, pairing?.tournamentId, pairing?.round, pairing?.board, pairing?.matchId)
            },
            onSync = { navController.navigateToSync(it) },
        )
    }
}

fun NavController.navigateToTournament() = navigate(TournamentRoute)

fun NavController.navigateToTournamentDetail(id: String) = navigate(TournamentDetailRoute(id))
