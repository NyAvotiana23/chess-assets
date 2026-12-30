package io.github.nyavotiana23.chessassets.feature.library

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.PlaceholderScreen
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

fun NavGraphBuilder.libraryGraph(navController: NavController) {
    composable<LibraryRoute> {
        PlaceholderScreen(stringResource(R.string.home_library), onBack = { navController.popBackStack() })
    }
}

fun NavController.navigateToLibrary() = navigate(LibraryRoute)
