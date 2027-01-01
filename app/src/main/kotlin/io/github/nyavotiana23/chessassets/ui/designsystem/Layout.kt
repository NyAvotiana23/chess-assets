package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R

/** A screen with a title bar and a back button. [content] receives a column already padded for the bars. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title, style = ChessAssetsType.titleL) },
                navigationIcon = {
                    IconButton(onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = actions,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), content = content)
    }
}

private const val EXPANDED_WIDTH_DP = 840
private const val PHOTO_RATIO = 16f / 9f

/** True from the "expanded" window size class (DESIGN §6). */
@Composable
@ReadOnlyComposable
fun isExpandedWidth(): Boolean = LocalConfiguration.current.screenWidthDp >= EXPANDED_WIDTH_DP

/** [inset] is 0 inside a parent that already has the side padding. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, inset: Dp = Spacing.m) {
    Text(
        text = text,
        style = ChessAssetsType.titleM,
        modifier = modifier.padding(horizontal = inset, vertical = Spacing.xs).semantics { heading() },
    )
}

/** One sentence and, optionally, a photo above it and one action. */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes photo: Int? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (photo != null) Photo(photo, Modifier.fillMaxWidth().aspectRatio(PHOTO_RATIO).clip(MaterialTheme.shapes.medium))
        Text(message, style = ChessAssetsType.body, color = ChessAssetsTheme.colors.textMuted, textAlign = TextAlign.Center)
        if (actionLabel != null) PrimaryButton(actionLabel, onAction)
    }
}

/** The (i) explanation sheet, at most 60 % of the screen height. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(title: String, text: String, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.l, vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(title, style = ChessAssetsType.titleM, modifier = Modifier.semantics { heading() })
            Text(text, style = ChessAssetsType.body)
        }
    }
}
