package io.github.nyavotiana23.chessassets.data

import androidx.room.withTransaction
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.BackupRepository
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.ImportMode
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.data.db.ChessAssetsDatabase
import io.github.nyavotiana23.chessassets.data.db.GameReviewEntity
import io.github.nyavotiana23.chessassets.data.db.GameRow
import io.github.nyavotiana23.chessassets.data.db.ManualProgressEntity
import io.github.nyavotiana23.chessassets.data.db.RepertoireEntity
import io.github.nyavotiana23.chessassets.data.db.TimeControlEntity
import io.github.nyavotiana23.chessassets.data.db.storageJson
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.serializer

private const val VERSION = 1

/** A backup is small text; anything bigger is not one of ours (zip bomb guard). */
private const val MAX_UNPACKED_BYTES = 64 * 1024 * 1024

private const val MANIFEST = "manifest.json"
private const val TOURNAMENTS = "tournaments/"
private const val GAMES = "games.json"
private const val PGN = "games.pgn"
private const val TIME_CONTROLS = "time_controls.json"
private const val SETTINGS = "settings.json"
private const val REPERTOIRE = "repertoire.json"
private const val PROGRESS = "manual_progress.json"

@Serializable
private data class Manifest(val version: Int, val created: Long)

@Serializable
private data class TournamentFile(val archived: Boolean, val events: List<TournamentEvent>)

private class Backup(
    val tournaments: Map<TournamentId, TournamentFile>,
    val games: List<GameRow>,
    val timeControls: List<TimeControlEntity>,
    val repertoire: List<RepertoireEntity>,
    val progress: List<ManualProgressEntity>,
    val settings: AppSettings,
)

/**
 * The zip of PRD F11. MERGE keeps what is on the device and adds the rest (a tournament is extended when the
 * backup continues the same log, progress is united, current settings stay); REPLACE restores the backup as is.
 */
internal class ZipBackupRepository(
    private val db: ChessAssetsDatabase,
    private val tournaments: RoomTournamentRepository,
    private val settings: SettingsRepository,
    private val dispatchers: DispatcherProvider,
) : BackupRepository {
    override suspend fun export(output: OutputStream) = withContext(dispatchers.io) {
        val currentSettings = settings.settings.first()
        // One transaction so the files agree with each other; the zip is written afterwards.
        val files = db.withTransaction { collect(currentSettings) }
        val zip = ZipOutputStream(output)
        files.forEach { (name, text) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.encodeToByteArray())
            zip.closeEntry()
        }
        zip.finish()
    }

    private suspend fun collect(currentSettings: AppSettings): Map<String, String> = buildMap {
        put(MANIFEST, encode(Manifest.serializer(), Manifest(VERSION, System.currentTimeMillis())))
        db.tournaments().ids().forEach { id ->
            val archived = db.tournaments().get(id)?.archived == true
            val file = TournamentFile(archived, tournaments.events(TournamentId(id)))
            put("$TOURNAMENTS$id.json", encode(TournamentFile.serializer(), file))
        }
        val games = db.games().all()
        put(GAMES, encode(games))
        put(PGN, games.joinToString("\n\n") { it.game.pgn.trim() })
        put(TIME_CONTROLS, encode(db.library().timeControls()))
        put(REPERTOIRE, encode(db.library().repertoire()))
        put(PROGRESS, encode(db.library().progress()))
        put(SETTINGS, encode(AppSettings.serializer(), currentSettings))
    }

    override suspend fun import(input: InputStream, mode: ImportMode) = withContext(dispatchers.io) {
        // Everything is read and parsed before the first write.
        val backup = parse(unzip(input))
        db.withTransaction {
            if (mode == ImportMode.REPLACE) clear()
            restore(backup)
        }
        // DataStore is outside the database transaction, so it goes last.
        if (mode == ImportMode.REPLACE) settings.update { backup.settings }
    }

    private fun unzip(input: InputStream): Map<String, String> {
        val files = mutableMapOf<String, String>()
        val zip = ZipInputStream(input)
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            val bytes = ByteArrayOutputStream()
            while (true) {
                val read = zip.read(buffer)
                if (read < 0) break
                total += read
                require(total <= MAX_UNPACKED_BYTES) { "backup too large" }
                bytes.write(buffer, 0, read)
            }
            files[entry.name] = bytes.toByteArray().decodeToString()
        }
        return files
    }

    private fun parse(files: Map<String, String>): Backup {
        fun file(name: String) = requireNotNull(files[name]) { "not a Chess Assets backup: $name is missing" }
        val manifest = decode(Manifest.serializer(), file(MANIFEST))
        require(manifest.version <= VERSION) { "backup made by a newer version of the app" }
        return Backup(
            tournaments = files.filterKeys { it.startsWith(TOURNAMENTS) && it.endsWith(".json") }.entries.associate {
                TournamentId(it.key.removePrefix(TOURNAMENTS).removeSuffix(".json")) to
                    decode(TournamentFile.serializer(), it.value)
            },
            games = decode(file(GAMES)),
            timeControls = decode(file(TIME_CONTROLS)),
            repertoire = decode(file(REPERTOIRE)),
            progress = decode(file(PROGRESS)),
            settings = decode(AppSettings.serializer(), file(SETTINGS)),
        )
    }

    private suspend fun clear() {
        db.tournaments().clear()
        db.games().clear()
        db.library().clearTimeControls()
        db.library().clearRepertoire()
        db.library().clearProgress()
    }

    /** Adds what is not there yet; after [clear] that is everything. */
    private suspend fun restore(backup: Backup) {
        backup.tournaments.forEach { (id, file) ->
            val local = tournaments.events(id)
            // A diverged log cannot be merged: the device's version wins.
            if (file.events.size > local.size && file.events.subList(0, local.size) == local) {
                tournaments.append(id, file.events.drop(local.size))
                if (local.isEmpty()) tournaments.setArchived(id, file.archived)
            }
        }
        backup.games.filter { db.games().get(it.game.id) == null }.forEach { row ->
            db.games().upsert(row.game)
            row.reviewJson?.let { db.games().upsertReview(GameReviewEntity(row.game.id, it)) }
        }
        val library = db.library()
        val controls = library.timeControls().map { it.id }.toSet()
        backup.timeControls.filter { it.id !in controls }.forEach { library.upsertTimeControl(it) }
        val favourites = library.repertoire().map { it.fen }.toSet()
        backup.repertoire.filter { it.fen !in favourites }.forEach { library.upsertRepertoire(it) }
        backup.progress.forEach { entry ->
            val local = library.progress(entry.lessonId)
            library.upsertProgress(
                entry.copy(read = entry.read || local?.read == true, solved = entry.solved + local?.solved.orEmpty()),
            )
        }
    }

    private fun <T> encode(serializer: KSerializer<T>, value: T): String = storageJson.encodeToString(serializer, value)

    private fun <T> decode(serializer: KSerializer<T>, text: String): T = storageJson.decodeFromString(serializer, text)

    private inline fun <reified T> encode(value: List<T>): String = encode(ListSerializer(serializer<T>()), value)

    private inline fun <reified T> decode(text: String): List<T> = decode(ListSerializer(serializer<T>()), text)
}
