package io.github.nyavotiana23.chessassets.feature.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsType
import io.github.nyavotiana23.chessassets.ui.designsystem.PhotoTile
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing
import io.github.nyavotiana23.chessassets.ui.designsystem.isExpandedWidth

enum class HomeDestination(val icon: ImageVector, @param:StringRes val label: Int, @param:StringRes val hint: Int = 0) {
    CLOCK(Icons.Outlined.Timer, R.string.home_clock, R.string.home_clock_hint),
    TOURNAMENT(Icons.Outlined.EmojiEvents, R.string.home_tournament, R.string.home_tournament_hint),
    PLAY(Icons.Outlined.Groups, R.string.home_play, R.string.home_play_hint),
    BOT(Icons.Outlined.SmartToy, R.string.home_bot, R.string.home_bot_hint),
    ANALYSIS(Icons.Outlined.Analytics, R.string.home_analysis, R.string.home_analysis_hint),
    OPENINGS(Icons.Outlined.TravelExplore, R.string.home_openings, R.string.home_openings_hint),
    MANUAL(Icons.AutoMirrored.Outlined.MenuBook, R.string.home_manual, R.string.home_manual_hint),
    LIBRARY(Icons.AutoMirrored.Outlined.LibraryBooks, R.string.home_library, R.string.home_library_hint),
    EDITOR(Icons.Outlined.EditNote, R.string.home_editor, R.string.home_editor_hint),

    /** In the title bar, not a tile. */
    SETTINGS(Icons.Outlined.Settings, R.string.home_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpen: (HomeDestination) -> Unit, modifier: Modifier = Modifier, continueRow: @Composable () -> Unit = {}) {
    val expanded = isExpandedWidth()
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), style = ChessAssetsType.titleL) },
                actions = {
                    // The navigation rail of a wide screen has the settings.
                    if (!expanded) {
                        IconButton({ onOpen(HomeDestination.SETTINGS) }) {
                            Icon(HomeDestination.SETTINGS.icon, stringResource(HomeDestination.SETTINGS.label))
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item { PhotoTiles(expanded, onOpen) }
            // DESIGN §5.1: the last active tournament and game.
            item { continueRow() }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = ChessAssetsTheme.colors.surface)) {
                    Tools.forEachIndexed { index, destination ->
                        if (index > 0) HorizontalDivider(Modifier.padding(start = Spacing.m + Spacing.l + Spacing.m))
                        ToolRow(destination) { onOpen(destination) }
                    }
                }
            }
        }
    }
}

private val Tools =
    listOf(HomeDestination.ANALYSIS, HomeDestination.OPENINGS, HomeDestination.MANUAL, HomeDestination.LIBRARY, HomeDestination.EDITOR)

/** The four features to play with. They grow with the font size, so the text always fits. */
@Composable
private fun PhotoTiles(expanded: Boolean, onOpen: (HomeDestination) -> Unit) {
    val unit = TileHeight * LocalDensity.current.fontScale.coerceAtLeast(1f)

    @Composable
    fun Tile(destination: HomeDestination, @DrawableRes photo: Int, modifier: Modifier, style: TextStyle = ChessAssetsType.titleM) =
        PhotoTile(photo, stringResource(destination.label), stringResource(destination.hint), { onOpen(destination) }, modifier, style)

    @Composable
    fun Clock(modifier: Modifier) = Tile(HomeDestination.CLOCK, R.drawable.photo_clock, modifier, ChessAssetsType.titleL)

    @Composable
    fun Others(modifier: Modifier) = Row(modifier, Arrangement.spacedBy(Spacing.s)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.s)) {
            Tile(HomeDestination.TOURNAMENT, R.drawable.photo_tournament, Modifier.weight(1f))
            Tile(HomeDestination.PLAY, R.drawable.photo_play, Modifier.weight(1f))
        }
        Tile(HomeDestination.BOT, R.drawable.photo_bot, Modifier.weight(1f).fillMaxHeight())
    }

    if (expanded) {
        Row(Modifier.height(unit * 2 + Spacing.s), Arrangement.spacedBy(Spacing.s)) {
            Clock(Modifier.weight(1f).fillMaxHeight())
            Others(Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Clock(Modifier.fillMaxWidth().height(unit * 1.4f))
            Others(Modifier.height(unit * 2 + Spacing.s))
        }
    }
}

private val TileHeight = 132.dp

@Composable
private fun ToolRow(destination: HomeDestination, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Spacing.m, vertical = Spacing.xs),
        Arrangement.spacedBy(Spacing.m),
        Alignment.CenterVertically,
    ) {
        Icon(destination.icon, contentDescription = null, tint = ChessAssetsTheme.colors.accent)
        Column {
            Text(stringResource(destination.label), style = ChessAssetsType.titleM)
            Text(stringResource(destination.hint), style = ChessAssetsType.bodyS, color = ChessAssetsTheme.colors.textMuted)
        }
    }
}
