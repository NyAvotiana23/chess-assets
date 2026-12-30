package io.github.nyavotiana23.chessassets.feature.manual

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.model.LessonProgress
import io.github.nyavotiana23.chessassets.core.model.ManualProgressRepository
import java.text.Normalizer
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LessonStatus { NEW, READ, DONE }

data class LessonItem(val id: String, val title: String, val status: LessonStatus)

data class ChapterItem(val id: String, val title: String, val lessons: List<LessonItem>)

/** [chapters] holds only the lessons matching [query]. */
data class ManualUiState(val loading: Boolean = true, val query: String = "", val chapters: List<ChapterItem> = emptyList())

sealed interface ManualAction {
    data class Load(val language: String) : ManualAction

    data class Query(val text: String) : ManualAction
}

@HiltViewModel
class ManualViewModel @Inject constructor(private val content: ManualContent, progress: ManualProgressRepository) : ViewModel() {
    private val chapters = MutableStateFlow<List<Chapter>?>(null)
    private val query = MutableStateFlow("")

    val state = combine(chapters, query, progress.observe()) { all, text, done ->
        ManualUiState(loading = all == null, query = text, chapters = all?.let { list(it, text, done) }.orEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), ManualUiState())

    fun onAction(action: ManualAction) {
        when (action) {
            is ManualAction.Load -> viewModelScope.launch { chapters.value = content.chapters(action.language) }
            is ManualAction.Query -> query.value = action.text
        }
    }

    private fun list(all: List<Chapter>, text: String, done: Map<String, LessonProgress>): List<ChapterItem> {
        val wanted = fold(text.trim())
        return all.mapNotNull { chapter ->
            val lessons = chapter.lessons.filter { wanted.isEmpty() || wanted in fold(searchText(it)) }
                .map { LessonItem(it.id, it.title, status(it, done[it.id])) }
            if (lessons.isEmpty()) null else ChapterItem(chapter.id, chapter.title, lessons)
        }
    }

    private fun status(lesson: Lesson, progress: LessonProgress?): LessonStatus = when {
        progress == null || !progress.read -> LessonStatus.NEW
        lesson.exercises.all { it.id in progress.solvedExercises } -> LessonStatus.DONE
        else -> LessonStatus.READ
    }

    private fun searchText(lesson: Lesson): String = buildString {
        appendLine(lesson.title)
        lesson.blocks.forEach {
            when (it) {
                is Block.Text -> appendLine(it.text.replace("**", ""))
                is Block.Diagram -> appendLine(it.caption.orEmpty())
                is Block.Exercise -> appendLine(it.prompt)
            }
        }
    }

    /** Case and accent insensitive: "echec" finds "échec". */
    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").replace('’', '\'').lowercase()

    private companion object {
        const val STOP_MILLIS = 5000L
        val MARKS = Regex("\\p{Mn}+")
    }
}
