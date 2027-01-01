package io.github.nyavotiana23.chessassets.tools.openingbuilder

import java.io.File
import java.sql.Connection
import java.sql.DriverManager

private val SCHEMA = listOf(
    "CREATE TABLE position (key INTEGER PRIMARY KEY, eco TEXT, name TEXT, cp INTEGER, mate INTEGER, depth INTEGER)",
    "CREATE TABLE move (key INTEGER NOT NULL, uci TEXT NOT NULL, san TEXT NOT NULL, lines INTEGER NOT NULL, " +
        "white INTEGER NOT NULL, draws INTEGER NOT NULL, black INTEGER NOT NULL, avg_rating INTEGER NOT NULL, " +
        "PRIMARY KEY (key, uci)) WITHOUT ROWID",
    "CREATE TABLE opening (eco TEXT NOT NULL, name TEXT NOT NULL, pgn TEXT NOT NULL, key INTEGER NOT NULL)",
    "CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)",
    "CREATE INDEX opening_name ON opening (name)",
    "CREATE INDEX opening_eco ON opening (eco)",
)

/** Writes [book] to a new database at [file] and returns its row counts. */
fun writeDatabase(file: File, book: Book, meta: Map<String, String>): String {
    file.absoluteFile.parentFile.mkdirs()
    file.delete()
    DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
        connection.createStatement().use { statement -> SCHEMA.forEach(statement::execute) }
        connection.autoCommit = false
        connection.insert(
            "INSERT INTO position VALUES (?, ?, ?, ?, ?, ?)",
            book.positions.map { (key, it) -> listOf(key, it.line?.eco, it.line?.name, it.eval?.cp, it.eval?.mate, it.eval?.depth) },
        )
        connection.insert(
            "INSERT INTO move VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            book.moves.map { (edge, it) ->
                listOf(edge.key, edge.uci, it.san, it.lines, it.white, it.draws, it.black, it.averageRating)
            },
        )
        connection.insert(
            "INSERT INTO opening VALUES (?, ?, ?, ?)",
            book.openings.sortedWith(compareBy({ it.line.eco }, { it.line.name }))
                .map { listOf(it.line.eco, it.line.name, it.line.pgn, it.key) },
        )
        connection.insert("INSERT INTO meta VALUES (?, ?)", meta.entries.map { listOf(it.key, it.value) })
        connection.commit()
        connection.autoCommit = true
        connection.createStatement().use { it.execute("VACUUM") }
    }
    return "${book.positions.size} positions, ${book.moves.size} moves, ${book.openings.size} openings"
}

private fun Connection.insert(sql: String, rows: List<List<Any?>>) {
    prepareStatement(sql).use { statement ->
        rows.forEach { row ->
            row.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.addBatch()
        }
        statement.executeBatch()
    }
}
