package io.github.nyavotiana23.chessassets.feature.manual

import io.github.nyavotiana23.chessassets.core.chess.Move
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.PositionValidator
import io.github.nyavotiana23.chessassets.core.chess.Rules
import io.github.nyavotiana23.chessassets.core.chess.Square
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

internal val testDispatchers = object : DispatcherProvider {
    override val main = Dispatchers.Unconfined
    override val io = Dispatchers.Unconfined
    override val default = Dispatchers.Unconfined
}

/** Unit tests run in the module directory, so the real assets are read. */
internal fun assetContent() = ManualContent(testDispatchers) { File("src/main/assets/$it").readText() }

/** Every FEN, arrow, step and solution of the bundled manual, in both languages. */
class ManualContentTest {
    private val english = runBlocking { assetContent().chapters("en") }
    private val french = runBlocking { assetContent().chapters("fr") }

    private fun position(fen: String, where: String): Position {
        val position = assertNotNull(Position.parse(fen), "$where: not a FEN: $fen")
        assertEquals(emptyList(), PositionValidator.validate(position), "$where: $fen")
        return position
    }

    private fun legal(position: Position, uci: String, where: String): Move {
        val move = assertNotNull(Move.parse(uci), "$where: $uci")
        assertTrue(move in Rules.legalMoves(position), "$where: illegal $uci in ${position.fen}")
        return move
    }

    @Test
    fun positionsAndMovesAreLegal() {
        for (lesson in (english + french).flatMap { it.lessons }) {
            lesson.blocks.forEachIndexed { index, block ->
                val where = "${lesson.id}#$index"
                when (block) {
                    is Block.Text -> assertTrue(block.text.split("**").size % 2 == 1, "$where: unbalanced bold")
                    is Block.Diagram -> diagram(block, where)
                    is Block.Exercise -> exercise(block, where)
                }
            }
        }
    }

    private fun diagram(block: Block.Diagram, where: String) {
        val start = position(block.fen, where)
        block.steps.fold(start) { position, uci -> Rules.play(position, legal(position, uci, where)) }
        block.highlights.forEach { assertNotNull(Square.parse(it), "$where: $it") }
        block.arrows.forEach { assertNotNull(Move.parse(it), "$where: $it") }
    }

    private fun exercise(block: Block.Exercise, where: String) {
        val position = position(block.fen, where)
        assertTrue(block.solutions.isNotEmpty(), "$where: no solution")
        block.solutions.forEach { legal(position, it, where) }
        if (block.mate) {
            // Every mate in one is accepted, and nothing else.
            val mates = Rules.legalMoves(position).filter { Rules.isCheckmate(Rules.play(position, it)) }.map { it.uci }
            assertEquals(mates.sorted(), block.solutions.sorted(), where)
        }
    }

    @Test
    fun bothLanguagesHaveTheSameStructure() {
        fun shape(chapters: List<Chapter>) = chapters.map { chapter ->
            chapter.id to chapter.lessons.map { lesson ->
                lesson.id to lesson.blocks.map {
                    when (it) {
                        is Block.Text -> "text"
                        is Block.Diagram -> it.copy(caption = it.caption?.let { "caption" })
                        is Block.Exercise -> it.copy(prompt = "")
                    }
                }
            }
        }
        assertEquals(shape(english), shape(french))
    }

    @Test
    fun idsAreUniqueAndChessLessonsHaveExercises() {
        val lessons = english.flatMap { it.lessons }
        assertEquals(CHAPTER_IDS, english.map { it.id })
        assertEquals(lessons.size, lessons.map { it.id }.toSet().size)
        val exercises = lessons.flatMap { it.exercises }
        assertEquals(exercises.size, exercises.map { it.id }.toSet().size)
        english.filter { it.id != "tournaments" }.flatMap { it.lessons }.forEach {
            assertTrue(it.exercises.size in 1..3, "${it.id}: ${it.exercises.size} exercises")
        }
    }
}
