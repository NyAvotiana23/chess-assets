package io.github.nyavotiana23.chessassets.data

import androidx.test.core.app.ApplicationProvider
import io.github.nyavotiana23.chessassets.core.chess.Position
import io.github.nyavotiana23.chessassets.core.chess.PositionKey
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The key scheme shared with `tools/opening-builder`: Zobrist key of the FEN with clocks "0 0". */
private fun key(fen: String) = PositionKey.of(requireNotNull(Position.parse("$fen 0 1")))

private val START = key("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -")

/** Against the real database shipped in the assets. */
@RunWith(RobolectricTestRunner::class)
class SqliteOpeningBookTest {
    private val book = SqliteOpeningBook(ApplicationProvider.getApplicationContext(), TestDispatchers)

    @Test
    fun movesFromTheStartPosition() = runBlocking {
        val moves = book.moves(START)
        assertEquals(20, moves.size)
        assertEquals("e2e4", moves.first().uci)
        assertTrue(moves.first().games > 10_000)
        assertTrue(moves.first().averageRating >= 2200)
        assertEquals(moves.sortedByDescending { it.games }.map { it.uci }, moves.map { it.uci })
        assertTrue(book.lineCounts(START).getValue("e2e4") > 1_000)
        assertNotNull(book.position(START)?.eval)
        assertEquals(emptyList(), book.moves(1L))
        assertNull(book.position(1L))
    }

    @Test
    fun searchByNameAndEcoThenNameThePath() = runBlocking {
        val najdorf = book.search("sicilian najdorf").first { it.name == "Sicilian Defense: Najdorf Variation" }
        assertEquals("B90", najdorf.eco)
        assertTrue(book.search("B90").any { it == najdorf })
        assertEquals(50, book.search("defense").size)
        assertEquals(emptyList(), book.search("%"))
        assertEquals(najdorf.name, book.position(najdorf.key)?.name)
        assertEquals(najdorf.name, book.nameForPath(listOf(START, najdorf.key, 1L))?.name)
        assertNull(book.nameForPath(listOf(START)))
    }

    @Test
    fun families() = runBlocking {
        for (letter in 'A'..'E') assertTrue(book.family(letter).all { it.eco.startsWith(letter) })
        assertTrue(book.family('b').size > 100)
    }

    @Test
    fun appKeysMatchTheDatabase() {
        assertEquals(START, PositionKey.of(Position.START))
    }
}
