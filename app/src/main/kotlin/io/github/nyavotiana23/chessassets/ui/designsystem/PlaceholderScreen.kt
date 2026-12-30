package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.nyavotiana23.chessassets.R

/** Stands in for a feature that is not built yet. */
@Composable
fun PlaceholderScreen(title: String, onBack: () -> Unit) {
    ScreenScaffold(title, onBack) { EmptyState(stringResource(R.string.coming_soon)) }
}
