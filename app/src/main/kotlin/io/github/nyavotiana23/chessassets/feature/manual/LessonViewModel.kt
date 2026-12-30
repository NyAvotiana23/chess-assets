package io.github.nyavotiana23.chessassets.feature.manual

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.core.chess.GameTree
import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.ManualProgressRepository
import io.github.nyavotiana23.chessassets.core.model.Side
import io.github.nyavotiana23.chessassets.ui.board.BoardArrow
import io.github.nyavotiana23.chessassets.ui.board.BoardController
import io.github.nyavotiana23.chessassets.ui.board.BoardIntent
import io.github.nyavotiana23.chessassets.ui.board.BoardInteraction
import io.github.nyavotiana23.chessassets.ui.board.BoardUiState
import io.github.nyavotiana23.chessassets.ui.board.FeedbackEvent
import io.github.nyavotiana23.chessassets.ui.board.moveEvent
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val ARROW_COLOR = 0xCC6FAF6B
private const val HIGHLIGHT_COLOR = 0xCCC9A45C

enum class ExerciseStatus { IDLE, WRONG, SOLVED, SHOWN }

data class DiagramState(val board: BoardUiState, val step: Int, val steps: Int, val san: String?)

data class ExerciseState(val board: BoardUiState, val status: ExerciseStatus, val solvedBefore: Boolean)

/** [diagrams] is keyed by block index, [exercises] by exercise id. */
data class LessonUiState(
    val lesson: Lesson? = null,
    val diagrams: Map<Int, DiagramState> = emptyMap(),
    val exercises: Map<String, ExerciseState> = emptyMap(),
)

sealed interface LessonAction {
    data class Load(val language: String) : LessonAction

    data object ReachedEnd : LessonAction

    data class Step(val block: Int, val step: Int) : LessonAction

    data class Board(val exerciseId: String, val intent: BoardIntent) : LessonAction

    data class Retry(val exerciseId: String) : LessonAction

    data class ShowSolution(val exerciseId: String) : LessonAction
}

sealed interface LessonEffect {
    data class Sound(val event: FeedbackEvent) : LessonEffect
}

@HiltViewModel
class LessonViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val content: ManualContent,
    private val progress: ManualProgressRepository,
) : ViewModel() {
    private val lessonId: String = checkNotNull(savedState["lessonId"])
    private val mutableState = MutableStateFlow(LessonUiState())
    val state = mutableState.asStateFlow()

    private val effectChannel = Channel<LessonEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    private val controllers = mutableMapOf<String, BoardController>()
    private var language: String? = null

    fun onAction(action: LessonAction) {
        when (action) {
            is LessonAction.Load -> load(action.language)
            LessonAction.ReachedEnd -> viewModelScope.launch { progress.markRead(lessonId) }
            is LessonAction.Step -> step(action.block, action.step)
            is LessonAction.Board -> play(action.exerciseId, action.intent)
            is LessonAction.Retry -> {
                controller(action.exerciseId)?.toStart()
                show(action.exerciseId, ExerciseStatus.IDLE)
            }
            is LessonAction.ShowSolution -> solution(action.exerciseId)
        }
    }

    private fun load(wanted: String) {
        // The screen sends this again after a rotation; the exercises in progress stay.
        if (wanted == language) return
        language = wanted
        viewModelScope.launch {
            val lesson = content.chapters(wanted).flatMap { it.lessons }.firstOrNull { it.id == lessonId } ?: return@launch
            val solved = progress.observe().first()[lessonId]?.solvedExercises.orEmpty()
            controllers.clear()
            lesson.exercises.forEach { controllers[it.id] = BoardController(GameTree.start(position(it.fen))) }
            mutableState.value = LessonUiState(
                lesson = lesson,
                diagrams = lesson.blocks.withIndex()
                    .mapNotNull { (index, block) -> (block as? Block.Diagram)?.let { index to diagram(it, 0) } }
                    .toMap(),
                exercises = lesson.exercises.associate {
                    it.id to ExerciseState(board(it.id, ExerciseStatus.IDLE), ExerciseStatus.IDLE, it.id in solved)
                },
            )
        }
    }

    private fun step(index: Int, step: Int) {
        val block = mutableState.value.lesson?.blocks?.getOrNull(index) as? Block.Diagram ?: return
        val shown = mutableState.value.diagrams[index]?.step ?: return
        val next = step.coerceIn(0, block.steps.size)
        if (next == shown) return
        val diagram = diagram(block, next)
        mutableState.update { it.copy(diagrams = it.diagrams + (index to diagram)) }
        if (next == shown + 1) {
            val before = diagram(block, shown).board.position
            val move = diagram.board.lastMove ?: return
            effectChannel.trySend(LessonEffect.Sound(moveEvent(before, move, diagram.board.position)))
        }
    }

    private fun play(id: String, intent: BoardIntent) {
        val controller = controller(id) ?: return
        val status = mutableState.value.exercises[id]?.status ?: return
        if (status != ExerciseStatus.IDLE) return
        val before = controller.position
        val move = controller.onIntent(intent)
        if (move == null) {
            show(id, status)
            return
        }
        effectChannel.trySend(LessonEffect.Sound(moveEvent(before, move, controller.position)))
        val right = move.uci in exercise(id)?.solutions.orEmpty()
        show(id, if (right) ExerciseStatus.SOLVED else ExerciseStatus.WRONG)
        if (right) viewModelScope.launch { progress.markSolved(lessonId, id) }
    }

    private fun solution(id: String) {
        val controller = controller(id) ?: return
        val move = exercise(id)?.solutions?.firstNotNullOfOrNull(Move::parse) ?: return
        controller.toStart()
        val before = controller.position
        if (!controller.play(move)) return
        effectChannel.trySend(LessonEffect.Sound(moveEvent(before, move, controller.position)))
        show(id, ExerciseStatus.SHOWN)
    }

    private fun exercise(id: String) = mutableState.value.lesson?.exercises?.firstOrNull { it.id == id }

    private fun controller(id: String) = controllers[id]

    private fun show(id: String, status: ExerciseStatus) {
        mutableState.update { state ->
            val exercise = state.exercises[id] ?: return@update state
            state.copy(exercises = state.exercises + (id to exercise.copy(board = board(id, status), status = status)))
        }
    }

    private fun board(id: String, status: ExerciseStatus): BoardUiState {
        val controller = checkNotNull(controllers[id])
        val interaction = if (status == ExerciseStatus.IDLE) BoardInteraction.SIDE_TO_MOVE else BoardInteraction.NONE
        // The side to solve is at the bottom.
        return controller.boardState(controller.tree.root.position.sideToMove, interaction)
    }

    private fun diagram(block: Block.Diagram, step: Int): DiagramState {
        var position = position(block.fen)
        var last: Move? = null
        var san: String? = null
        for (uci in block.steps.take(step)) {
            val move = Move.parse(uci)?.takeIf { it in Rules.legalMoves(position) } ?: break
            san = "${position.fullmoveNumber}${if (position.sideToMove == Side.WHITE) "." else "…"} ${Rules.san(position, move)}"
            position = Rules.play(position, move)
            last = move
        }
        val arrows = if (step == 0) block.arrows.mapNotNull(::arrow) + block.highlights.mapNotNull(::circle) else emptyList()
        val board = BoardUiState(
            position = position,
            orientation = if (block.flip) Side.BLACK else Side.WHITE,
            lastMove = last,
            arrows = arrows,
            interaction = BoardInteraction.NONE,
        )
        return DiagramState(board, step, block.steps.size, san)
    }

    private fun position(fen: String): Position = requireNotNull(Position.parse(fen)) { "bad FEN in the manual: $fen" }

    private fun arrow(uci: String) = Move.parse(uci)?.let { BoardArrow(it.from, it.to, ARROW_COLOR) }

    private fun circle(name: String) = Square.parse(name)?.let { BoardArrow(it, it, HIGHLIGHT_COLOR) }
}
