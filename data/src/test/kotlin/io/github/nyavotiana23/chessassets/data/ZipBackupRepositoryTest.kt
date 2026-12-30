package io.github.nyavotiana23.chessassets.data

import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.ImportMode
import io.github.nyavotiana23.chessassets.core.model.ThemeMode
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ZipBackupRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val devices = mutableListOf<Device>()

    private inner class Device {
        val db = memoryDatabase()
        val tournaments = RoomTournamentRepository(db, TestDispatchers, ::fakeReduce)
        val games = RoomGameRepository(db)
        val controls = RoomTimeControlRepository(db)
        val repertoire = RoomRepertoireRepository(db)
        val progress = RoomManualProgressRepository(db)
        val settings = settingsIn(folder.newFolder(), scope)
        val backup = ZipBackupRepository(db, tournaments, settings, TestDispatchers)

        suspend fun export() = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()

        suspend fun import(zip: ByteArray, mode: ImportMode) = backup.import(ByteArrayInputStream(zip), mode)

        suspend fun content() = listOf(
            tournaments.observeAll().first(),
            tournaments.events(ID),
            games.observeAll().first(),
            controls.observe().first(),
            repertoire.observeAll().first(),
            progress.observe().first(),
            settings.settings.first(),
        )
    }

    private fun device() = Device().also(devices::add)

    private suspend fun filled() = device().apply {
        tournaments.append(ID, eventLog(25))
        tournaments.setArchived(ID, true)
        games.save(GAME)
        controls.save(BLITZ)
        repertoire.save(RepertoireEntry("fen", "label", 1))
        progress.markSolved("l", "1")
        settings.update { it.copy(theme = ThemeMode.LIGHT) }
    }

    @After
    fun close() {
        scope.cancel()
        devices.forEach { it.db.close() }
    }

    @Test
    fun replaceRestoresEverything() = runBlocking {
        val source = filled()
        val target = device()
        target.games.save(GAME.copy(id = GameId("gone")))

        val zip = source.export()
        target.import(zip, ImportMode.REPLACE)

        assertEquals(source.content(), target.content())
        val names = ZipInputStream(ByteArrayInputStream(zip)).use { stream -> generateSequence { stream.nextEntry?.name }.toList() }
        assertTrue(listOf("manifest.json", "tournaments/t.json", "games.pgn", "settings.json").all { it in names })
    }

    @Test
    fun mergeKeepsLocalDataAndExtendsTournaments() = runBlocking {
        val source = filled()
        val target = device()
        target.tournaments.append(ID, eventLog(10))
        target.games.save(GAME.copy(id = GameId("local"), createdAt = 1))
        target.games.save(GAME.copy(white = "Local"))
        target.progress.markRead("l")

        target.import(source.export(), ImportMode.MERGE)

        assertEquals(eventLog(25), target.tournaments.events(ID))
        assertEquals(listOf("Local", "A"), target.games.observeAll().first().map { it.white })
        assertEquals(true to setOf("1"), target.progress.observe().first().getValue("l").let { it.read to it.solvedExercises })
        assertEquals(ThemeMode.DARK, target.settings.settings.first().theme)
    }

    @Test
    fun aBadFileChangesNothing() = runBlocking {
        val target = filled()
        val before = target.content()
        val broken = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use {
                it.putNextEntry(ZipEntry("manifest.json"))
                it.write("""{"version":1,"created":0}""".toByteArray())
            }
        }.toByteArray()

        assertFailsWith<IllegalArgumentException> { target.import(broken, ImportMode.REPLACE) }
        assertFailsWith<IllegalArgumentException> { target.import("not a zip".toByteArray(), ImportMode.REPLACE) }
        assertEquals(before, target.content())
    }

    private companion object {
        val ID = TournamentId("t")
    }
}
