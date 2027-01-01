package io.github.nyavotiana23.chessassets.feature.manual

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.ui.designsystem.EmptyState
import io.github.nyavotiana23.chessassets.ui.designsystem.InputField
import io.github.nyavotiana23.chessassets.ui.designsystem.PhotoBanner
import io.github.nyavotiana23.chessassets.ui.designsystem.ScreenScaffold
import io.github.nyavotiana23.chessassets.ui.designsystem.SectionHeader
import io.github.nyavotiana23.chessassets.ui.designsystem.Sizes
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

@Composable
fun ManualScreen(state: ManualUiState, onAction: (ManualAction) -> Unit, onOpen: (String) -> Unit, onBack: () -> Unit) {
    ScreenScaffold(stringResource(R.string.home_manual), onBack) {
        InputField(
            state.query,
            { onAction(ManualAction.Query(it)) },
            stringResource(R.string.manual_search),
            Modifier.padding(horizontal = Spacing.m),
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        )
        if (!state.loading && state.chapters.isEmpty()) {
            EmptyState(stringResource(R.string.manual_no_result))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            // A search shows only its results.
            if (state.query.isBlank()) {
                item(key = "photo") { PhotoBanner(R.drawable.photo_manual, BannerHeight, Modifier.padding(top = Spacing.m)) }
            }
            state.chapters.forEach { chapter ->
                item(key = chapter.id) { SectionHeader(chapter.title, Modifier.padding(top = Spacing.s)) }
                items(chapter.lessons, key = { it.id }) { lesson -> LessonRow(lesson) { onOpen(lesson.id) } }
            }
        }
    }
}

private val BannerHeight = 168.dp

@Composable
private fun LessonRow(lesson: LessonItem, onClick: () -> Unit) {
    val (icon, label) = when (lesson.status) {
        LessonStatus.NEW -> Icons.Rounded.RadioButtonUnchecked to R.string.manual_status_new
        LessonStatus.READ -> Icons.Rounded.RadioButtonChecked to R.string.manual_status_read
        LessonStatus.DONE -> Icons.Rounded.CheckCircle to R.string.manual_status_done
    }
    ListItem(
        headlineContent = { Text(lesson.title) },
        trailingContent = { Icon(icon, stringResource(label)) },
        modifier = Modifier.heightIn(min = Sizes.touchTarget).clickable(onClick = onClick),
    )
}

@Preview
@Composable
private fun ManualPreview() {
    val lessons = listOf(LessonItem("board", "The board and the setup", LessonStatus.DONE))
    ManualScreen(ManualUiState(loading = false, chapters = listOf(ChapterItem("rules", "Rules", lessons))), {}, {}, {})
}
