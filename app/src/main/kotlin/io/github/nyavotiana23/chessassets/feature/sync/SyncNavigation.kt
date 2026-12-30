package io.github.nyavotiana23.chessassets.feature.sync

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

/** Without [tournamentId] the screen joins (scan) or shares games. */
@Serializable
data class SyncRoute(val tournamentId: String? = null)

fun NavGraphBuilder.syncGraph(navController: NavController) {
    composable<SyncRoute> {
        PlaceholderScreen(stringResource(R.string.home_tournament), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToSync(tournamentId: String? = null) = navigate(SyncRoute(tournamentId))
