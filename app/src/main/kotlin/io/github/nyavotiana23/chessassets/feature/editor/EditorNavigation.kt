package io.github.nyavotiana23.chessassets.feature.editor

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

/** [fen] is the position to start editing from. */
@Serializable
data class EditorRoute(val fen: String? = null)

fun NavGraphBuilder.editorGraph(navController: NavController) {
    composable<EditorRoute> {
        PlaceholderScreen(stringResource(R.string.home_editor), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToEditor(fen: String? = null) = navigate(EditorRoute(fen))
