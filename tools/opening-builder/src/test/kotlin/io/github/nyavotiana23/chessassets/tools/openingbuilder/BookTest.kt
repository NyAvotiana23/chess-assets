package io.github.nyavotiana23.chessassets.tools.openingbuilder

import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

private const val NAJDORF = "1. e4 c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 a6"

private val TSV = """
eco	name	pgn
B90	Sicilian Defense: Najdorf Variation	$NAJDORF
B20	Sicilian Defense	1. e4 c5
""".trimIndent()

class BookTest {
    @Test
    fun knownLineIsNamedInTheDatabase(@TempDir dir: File) {
        val file = File(dir, "openings.db")
        writeDatabase(file, buildBook(parseTsv(TSV)), mapOf("build" to "test"))

        val key = positionKey("rnbqkb1r/1p2pppp/p2p1n2/8/3NP3/2N5/PPP2PPP/R1BQKB1R w KQkq - 0 6")
        DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT eco, name FROM position WHERE key = $key").use {
                    it.next()
                    assertEquals("B90" to "Sicilian Defense: Najdorf Variation", it.getString(1) to it.getString(2))
                }
                // Both lines go through 1. e4.
                statement.executeQuery("SELECT lines, san FROM move WHERE uci = 'e2e4'").use {
                    it.next()
                    assertEquals(2 to "e4", it.getInt(1) to it.getString(2))
                }
            }
        }
    }

    @Test
    fun gamesFillTheTree(@TempDir dir: File) {
        fun game(event: String, elo: Int, result: String, moves: String) =
            "[Event \"$event\"]\n[Result \"$result\"]\n[WhiteElo \"$elo\"]\n[BlackElo \"2300\"]\n\n$moves $result\n\n"
        val pgn = File(dir, "games.pgn")
        pgn.writeText(
            game("Rated Rapid game", 2500, "1-0", "1. e4 { [%clk 0:10:00] } 1... c5?! 2. Nf3\nd6") +
                game("Rated Classical game", 2300, "1/2-1/2", "1. e4 c5 2. d4") +
                // Too fast, and too weak.
                game("Rated Blitz game", 2500, "0-1", "1. e4 c5 2. Nf3") +
                game("Rated Rapid game", 2100, "0-1", "1. e4 c5 2. Nf3"),
        )
        val book = buildBook(parseTsv(TSV))
        assertEquals(2, addGames(book, listOf(pgn), minGames = 2))
        val start = positionKey("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        val e4 = book.moves.getValue(Edge(start, "e2e4"))
        assertEquals(listOf(1, 1, 0), listOf(e4.white, e4.draws, e4.black))
        assertEquals(2350, e4.averageRating)
        // Reached by one game only: known from the names, not from the games.
        val sicilian = positionKey("rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2")
        assertEquals(0, book.moves.getValue(Edge(sicilian, "g1f3")).white)
        assertEquals(null, book.moves[Edge(sicilian, "d2d4")])
    }

    @Test
    fun evaluationsAreFromWhitesPointOfView() {
        val output = sequenceOf(
            "info depth 17 score cp 30 nodes 1",
            "info depth 18 score cp 42 nodes 1",
            "info depth 18 score cp 90 lowerbound nodes 1",
            "bestmove e7e5",
        )
        assertEquals(Eval(-42, null, 18), readEval(output, blackToMove = true))
        assertEquals(Eval(null, 3, 9), readEval(sequenceOf("info depth 9 score mate 3", "bestmove a1a8"), blackToMove = false))
    }

    @Test
    fun keyIgnoresClocksAndAnEnPassantSquareNobodyCanUse() {
        val after = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq"
        assertEquals(positionKey("$after e3 0 1"), positionKey("$after - 7 9"))
    }
}
