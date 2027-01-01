package io.github.nyavotiana23.chessassets.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nyavotiana23.chessassets.core.chess.BookMove
import io.github.nyavotiana23.chessassets.core.chess.BookPosition
import io.github.nyavotiana23.chessassets.core.chess.EngineScore
import io.github.nyavotiana23.chessassets.core.chess.Opening
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withContext

private const val ASSET = "openings.db"

/** The asset's `meta.build`, kept beside it so it can be read without copying the database. */
private const val BUILD_ASSET = "openings.db.build"

private const val SEARCH_LIMIT = 50

/**
 * Reads the bundled `openings.db`, built by `tools/opening-builder`. The rare named lines have no game statistics:
 * [BookMove.white], [BookMove.draws] and [BookMove.black] are 0 there, and [lineCounts] says how many named
 * openings go through the move.
 */
@Singleton
class SqliteOpeningBook @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider,
) : OpeningBook {
    private val db: SQLiteDatabase by lazy { open() }

    /** Most played first, then most named openings. */
    override suspend fun moves(key: Long): List<BookMove> = query(
        "SELECT uci, white, draws, black, avg_rating FROM move WHERE key = ? ORDER BY white + draws + black DESC, lines DESC, uci",
        listOf(key.toString()),
    ) { BookMove(it.getString(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getInt(4)) }

    /** UCI move to the number of named openings passing through it. */
    suspend fun lineCounts(key: Long): Map<String, Int> =
        query("SELECT uci, lines FROM move WHERE key = ?", listOf(key.toString())) { it.getString(0) to it.getInt(1) }.toMap()

    override suspend fun position(key: Long): BookPosition? =
        query("SELECT eco, name, cp, mate, depth FROM position WHERE key = ?", listOf(key.toString())) {
            val eval = when {
                !it.isNull(3) -> EngineScore.Mate(it.getInt(3))
                !it.isNull(2) -> EngineScore.Cp(it.getInt(2))
                else -> null
            }
            BookPosition(it.getString(0), it.getString(1), eval, if (it.isNull(4)) null else it.getInt(4))
        }.firstOrNull()

    /** Every word must appear in the name, or the ECO code must start with [text]. */
    override suspend fun search(text: String): List<Opening> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val byName = words.joinToString(" AND ") { "name LIKE ? ESCAPE '\\'" }
        val patterns = words.map { "%${escapeLike(it)}%" } + "${escapeLike(text.trim())}%"
        return openings("WHERE ($byName) OR eco LIKE ? ESCAPE '\\' ORDER BY eco, name LIMIT $SEARCH_LIMIT", patterns)
    }

    override suspend fun family(ecoLetter: Char): List<Opening> =
        openings("WHERE eco LIKE ? ORDER BY eco, name", listOf("${ecoLetter.uppercaseChar()}%"))

    private suspend fun openings(clause: String, args: List<String>): List<Opening> =
        query("SELECT eco, name, pgn, key FROM opening $clause", args) {
            Opening(it.getString(0), it.getString(1), it.getString(2), it.getLong(3))
        }

    private suspend fun <T> query(sql: String, args: List<String>, row: (Cursor) -> T): List<T> = withContext(dispatchers.io) {
        db.rawQuery(sql, args.toTypedArray()).use { cursor -> buildList { while (cursor.moveToNext()) add(row(cursor)) } }
    }

    private fun escapeLike(text: String) = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun open(): SQLiteDatabase {
        val file = File(context.filesDir, ASSET)
        val wanted = context.assets.open(BUILD_ASSET).use { it.readBytes().decodeToString().trim() }
        if (buildOf(file) != wanted) {
            // Copy then rename, so an interrupted copy is never opened.
            val temp = File(context.filesDir, "$ASSET.tmp")
            context.assets.open(ASSET).use { input -> temp.outputStream().use { input.copyTo(it) } }
            check(temp.renameTo(file)) { "cannot install $ASSET" }
        }
        return openReadOnly(file)
    }

    private fun openReadOnly(file: File): SQLiteDatabase =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)

    private fun buildOf(file: File): String? {
        if (!file.exists()) return null
        return try {
            openReadOnly(file).use(::readBuild)
        } catch (_: SQLiteException) {
            null // Damaged copy: install it again.
        }
    }

    private fun readBuild(db: SQLiteDatabase): String? =
        db.rawQuery("SELECT v FROM meta WHERE k = 'build'", null).use { if (it.moveToFirst()) it.getString(0) else null }
}

/** The deepest named position on the path [keys] (start first), which names the current position (PRD F5.4). */
suspend fun OpeningBook.nameForPath(keys: List<Long>): BookPosition? {
    for (key in keys.asReversed()) {
        position(key)?.takeIf { it.name != null }?.let { return it }
    }
    return null
}
