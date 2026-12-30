package io.github.nyavotiana23.chessassets.feature.clock

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/**
 * [timeControlJson] is a serialized TimeControl; the others come from a pairing (PRD F2.30). For a knockout
 * game [matchId] is set and [board] is the index of the game in the match.
 */
@Serializable
data class ClockRoute(
    val timeControlJson: String? = null,
    val tournamentId: String? = null,
    val round: Int? = null,
    val board: Int? = null,
    val matchId: String? = null,
)

fun NavGraphBuilder.clockGraph(navController: NavController) {
    composable<ClockRoute> {
        ClockScreenRoute(onClose = { navController.popBackStack() })
    }
}

fun NavController.navigateToClock(
    timeControlJson: String? = null,
    tournamentId: String? = null,
    round: Int? = null,
    board: Int? = null,
    matchId: String? = null,
) = navigate(ClockRoute(timeControlJson, tournamentId, round, board, matchId))
