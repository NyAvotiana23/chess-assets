package io.github.nyavotiana23.chessassets.data

import androidx.room.withTransaction
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.LessonProgress
import io.github.nyavotiana23.chessassets.core.model.ManualProgressRepository
import io.github.nyavotiana23.chessassets.data.db.ChessAssetsDatabase
import io.github.nyavotiana23.chessassets.data.db.GameEntity
import io.github.nyavotiana23.chessassets.data.db.GameReviewEntity
import io.github.nyavotiana23.chessassets.data.db.GameRow
import io.github.nyavotiana23.chessassets.data.db.ManualProgressEntity
import io.github.nyavotiana23.chessassets.data.db.RepertoireEntity
import io.github.nyavotiana23.chessassets.data.db.TimeControlEntity
import io.github.nyavotiana23.chessassets.data.db.storageJson
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomGameRepository @Inject constructor(private val db: ChessAssetsDatabase) : GameRepository {
    private val dao = db.games()

    override fun observeAll(): Flow<List<SavedGame>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    override suspend fun get(id: GameId): SavedGame? = dao.get(id.value)?.toModel()

    override suspend fun save(game: SavedGame) = db.withTransaction {
        dao.upsert(
            GameEntity(
                id = game.id.value,
                pgn = game.pgn,
                white = game.white,
                black = game.black,
                result = game.result,
                source = game.source,
                openingName = game.openingName,
                createdAt = game.createdAt,
            ),
        )
        val review = game.reviewJson
        if (review == null) dao.deleteReview(game.id.value) else dao.upsertReview(GameReviewEntity(game.id.value, review))
    }

    override suspend fun delete(id: GameId) = dao.delete(id.value)

    override suspend fun rename(id: GameId, white: String, black: String) = db.withTransaction {
        val game = dao.get(id.value)?.game ?: return@withTransaction
        val pgn = setPgnTag(setPgnTag(game.pgn, "Black", black), "White", white)
        dao.upsert(game.copy(white = white, black = black, pgn = pgn))
    }

    private fun GameRow.toModel() = SavedGame(
        id = GameId(game.id),
        pgn = game.pgn,
        white = game.white,
        black = game.black,
        result = game.result,
        source = game.source,
        openingName = game.openingName,
        createdAt = game.createdAt,
        reviewJson = reviewJson,
    )
}

/** Sets one header tag of a single PGN game, adding it when missing. The rest of the text is untouched. */
internal fun setPgnTag(pgn: String, tag: String, value: String): String {
    val line = "[$tag \"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\"]"
    val existing = Regex("""^\[$tag\s+"(?:[^"\\]|\\.)*"]""", RegexOption.MULTILINE)
    return when {
        existing.containsMatchIn(pgn) -> existing.replaceFirst(pgn, Regex.escapeReplacement(line))
        pgn.startsWith("[") -> "$line\n$pgn"
        else -> "$line\n\n$pgn"
    }
}

internal class RoomTimeControlRepository @Inject constructor(private val db: ChessAssetsDatabase) : TimeControlRepository {
    private val dao = db.library()

    override fun observe(): Flow<List<SavedTimeControl>> = dao.observeTimeControls().map { rows ->
        // A row written by a newer, incompatible version is skipped rather than crashing the list.
        rows.mapNotNull { row ->
            runCatching { storageJson.decodeFromString(TimeControl.serializer(), row.controlJson) }.getOrNull()
                ?.let { SavedTimeControl(row.id, it, row.sortOrder) }
        }
    }

    override suspend fun save(control: SavedTimeControl) = dao.upsertTimeControl(
        TimeControlEntity(control.id, storageJson.encodeToString(TimeControl.serializer(), control.control), control.order),
    )

    override suspend fun delete(id: String) = dao.deleteTimeControl(id)

    override suspend fun reorder(ids: List<String>) = db.withTransaction {
        ids.forEachIndexed { index, id -> dao.setOrder(id, index) }
    }
}

internal class RoomRepertoireRepository @Inject constructor(db: ChessAssetsDatabase) : RepertoireRepository {
    private val dao = db.library()

    override fun observeAll(): Flow<List<RepertoireEntry>> =
        dao.observeRepertoire().map { rows -> rows.map { RepertoireEntry(it.fen, it.label, it.createdAt) } }

    override suspend fun save(entry: RepertoireEntry) = dao.upsertRepertoire(RepertoireEntity(entry.fen, entry.label, entry.createdAt))

    override suspend fun delete(fen: String) = dao.deleteRepertoire(fen)
}

internal class RoomManualProgressRepository @Inject constructor(private val db: ChessAssetsDatabase) : ManualProgressRepository {
    private val dao = db.library()

    override fun observe(): Flow<Map<String, LessonProgress>> = dao.observeProgress().map { rows ->
        rows.associate { it.lessonId to LessonProgress(it.lessonId, it.read, it.solved) }
    }

    override suspend fun markRead(lessonId: String) = change(lessonId) { it.copy(read = true) }

    override suspend fun markSolved(lessonId: String, exerciseId: String) = change(lessonId) { it.copy(solved = it.solved + exerciseId) }

    private suspend fun change(lessonId: String, transform: (ManualProgressEntity) -> ManualProgressEntity) = db.withTransaction {
        dao.upsertProgress(transform(dao.progress(lessonId) ?: ManualProgressEntity(lessonId, false, emptySet())))
    }
}
