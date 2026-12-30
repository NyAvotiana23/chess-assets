package io.github.nyavotiana23.chessassets.feature.manual

import androidx.lifecycle.SavedStateHandle
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.model.LessonProgress
import io.github.nyavotiana23.chessassets.core.model.ManualProgressRepository
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private class FakeProgress : ManualProgressRepository {
    val flow = MutableStateFlow(emptyMap<String, LessonProgress>())

    override fun observe() = flow

    override suspend fun markRead(lessonId: String) = change(lessonId) { it.copy(read = true) }

    override suspend fun markSolved(lessonId: String, exerciseId: String) =
        change(lessonId) { it.copy(solvedExercises = it.solvedExercises + exerciseId) }

    private fun change(id: String, block: (LessonProgress) -> LessonProgress) =
        flow.update { it + (id to block(it[id] ?: LessonProgress(id, false, emptySet()))) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ManualViewModelTest {
    private val progress = FakeProgress()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun lesson(id: String) = LessonViewModel(SavedStateHandle(mapOf("lessonId" to id)), assetContent(), progress)
        .also { it.onAction(LessonAction.Load("en")) }

    private fun LessonViewModel.play(exercise: String, uci: String) =
        onAction(LessonAction.Board(exercise, BoardIntent.MovePiece(requireNotNull(Move.parse(uci)))))

    private fun LessonViewModel.status(exercise: String) = state.value.exercises.getValue(exercise).status

    @Test
    fun wrongThenRightMoveIsSaved() {
        val viewModel = lesson("fork")
        viewModel.play("fork-1", "e1f2")
        assertEquals(ExerciseStatus.WRONG, viewModel.status("fork-1"))
        assertEquals(emptyMap(), progress.flow.value)

        viewModel.onAction(LessonAction.Retry("fork-1"))
        assertEquals(ExerciseStatus.IDLE, viewModel.status("fork-1"))
        viewModel.play("fork-1", "g4f6")
        assertEquals(ExerciseStatus.SOLVED, viewModel.status("fork-1"))
        assertEquals(setOf("fork-1"), progress.flow.value.getValue("fork").solvedExercises)
    }

    @Test
    fun solutionIsShownWithoutCountingAsSolved() {
        val viewModel = lesson("fork")
        viewModel.onAction(LessonAction.ShowSolution("fork-1"))
        assertEquals(ExerciseStatus.SHOWN, viewModel.status("fork-1"))
        assertEquals(emptyMap(), progress.flow.value)
    }

    @Test
    fun diagramStepsAndReadingAreTracked() {
        val viewModel = lesson("fork")
        val index = viewModel.state.value.diagrams.keys.first()
        viewModel.onAction(LessonAction.Step(index, 1))
        assertEquals("1. Nc7+", viewModel.state.value.diagrams.getValue(index).san)
        viewModel.onAction(LessonAction.ReachedEnd)
        assertEquals(true, progress.flow.value.getValue("fork").read)
    }

    @Test
    fun listSearchesWithoutAccentsAndShowsProgress() = runTest {
        progress.markRead("fork")
        val viewModel = ManualViewModel(assetContent(), progress)
        viewModel.onAction(ManualAction.Load("fr"))
        viewModel.onAction(ManualAction.Query("echec a la decouverte"))
        val found = viewModel.state.first { !it.loading }.chapters.flatMap { it.lessons }.map { it.id }
        assertEquals(true, "discovered-check" in found)

        viewModel.onAction(ManualAction.Query(""))
        val fork = viewModel.state.first { it.query.isEmpty() && !it.loading }
            .chapters.flatMap { it.lessons }.first { it.id == "fork" }
        assertEquals(LessonStatus.READ, fork.status)
    }
}
