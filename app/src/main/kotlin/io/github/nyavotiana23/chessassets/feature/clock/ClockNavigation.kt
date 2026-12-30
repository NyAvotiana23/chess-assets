package io.github.nyavotiana23.chessassets.feature.clock

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

/** [timeControlJson] is a serialized TimeControl; the last three come from a pairing (PRD F2.30). */
@Serializable
data class ClockRoute(
    val timeControlJson: String? = null,
    val tournamentId: String? = null,
    val round: Int? = null,
    val board: Int? = null,
)

fun NavGraphBuilder.clockGraph(navController: NavController) {
    composable<ClockRoute> {
        PlaceholderScreen(stringResource(R.string.home_clock), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToClock(timeControlJson: String? = null, tournamentId: String? = null, round: Int? = null, board: Int? = null) =
    navigate(ClockRoute(timeControlJson, tournamentId, round, board))
