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
    fun keyIgnoresClocksAndAnEnPassantSquareNobodyCanUse() {
        val after = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq"
        assertEquals(positionKey("$after e3 0 1"), positionKey("$after - 7 9"))
    }
}
