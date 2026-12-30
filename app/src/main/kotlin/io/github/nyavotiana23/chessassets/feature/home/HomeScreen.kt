package io.github.nyavotiana23.chessassets.feature.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

enum class HomeDestination(val icon: ImageVector, @StringRes val label: Int, @StringRes val hint: Int = 0) {
    CLOCK(Icons.Outlined.Timer, R.string.home_clock, R.string.home_clock_hint),
    TOURNAMENT(Icons.Outlined.EmojiEvents, R.string.home_tournament, R.string.home_tournament_hint),
    PLAY(Icons.Outlined.Groups, R.string.home_play, R.string.home_play_hint),
    BOT(Icons.Outlined.SmartToy, R.string.home_bot, R.string.home_bot_hint),
    ANALYSIS(Icons.Outlined.Analytics, R.string.home_analysis, R.string.home_analysis_hint),
    OPENINGS(Icons.Outlined.TravelExplore, R.string.home_openings, R.string.home_openings_hint),
    MANUAL(Icons.Outlined.MenuBook, R.string.home_manual, R.string.home_manual_hint),
    LIBRARY(Icons.Outlined.LibraryBooks, R.string.home_library, R.string.home_library_hint),
    EDITOR(Icons.Outlined.EditNote, R.string.home_editor, R.string.home_editor_hint),

    /** In the title bar, not a tile. */
    SETTINGS(Icons.Outlined.Settings, R.string.home_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpen: (HomeDestination) -> Unit, modifier: Modifier = Modifier, continueRow: @Composable () -> Unit = {}) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), style = ChessAssetsType.titleL) },
                actions = {
                    IconButton({ onOpen(HomeDestination.SETTINGS) }) {
                        Icon(HomeDestination.SETTINGS.icon, stringResource(HomeDestination.SETTINGS.label))
                    }
                },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(Spacing.xxl * 3),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            items(HomeDestination.entries.filter { it != HomeDestination.SETTINGS }) { destination ->
                FeatureTile(destination, onClick = { onOpen(destination) })
            }
            // DESIGN §5.1: the last active tournament.
            item(span = { GridItemSpan(maxLineSpan) }) { continueRow() }
        }
    }
}

@Composable
private fun FeatureTile(destination: HomeDestination, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = ChessAssetsTheme.colors.surface)) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.xxl * 2).padding(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Icon(destination.icon, contentDescription = null, tint = ChessAssetsTheme.colors.accent)
            Text(stringResource(destination.label), style = ChessAssetsType.titleM)
            Text(stringResource(destination.hint), style = ChessAssetsType.bodyS, color = ChessAssetsTheme.colors.textMuted)
        }
    }
}
