package io.github.nyavotiana23.chessassets.data

import io.github.nyavotiana23.chessassets.core.chess.GameSource
import io.github.nyavotiana23.chessassets.core.chess.RepertoireEntry
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.clock.Period
import io.github.nyavotiana23.chessassets.core.clock.SavedTimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControl
import io.github.nyavotiana23.chessassets.core.clock.TimeControlMode
import io.github.nyavotiana23.chessassets.core.model.AnimationSpeed
import io.github.nyavotiana23.chessassets.core.model.AppLanguage
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.BoardSettings
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.GameplaySettings
import io.github.nyavotiana23.chessassets.core.model.LessonProgress
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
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

internal val GAME = SavedGame(
    id = GameId("g"),
    pgn = "[Event \"?\"]\n[White \"A\"]\n[Black \"B\"]\n\n1. e4 e5 *",
    white = "A",
    black = "B",
    result = GameResult.DRAW,
    source = GameSource.BOT,
    openingName = "King's Pawn",
    createdAt = 5,
    reviewJson = """{"plies":[]}""",
)

internal val BLITZ = SavedTimeControl("b", TimeControl("3+2", listOf(Period(null, 3.minutes, TimeControlMode.Fischer(2.seconds)))), 1)

@RunWith(RobolectricTestRunner::class)
class RoomRepositoriesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val db = memoryDatabase()
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    @After
    fun close() {
        scope.cancel()
        db.close()
    }

    @Test
    fun games() = runBlocking {
        val games = RoomGameRepository(db)
        games.save(GAME)
        games.save(GAME.copy(id = GameId("newer"), createdAt = 9, reviewJson = null))
        assertEquals(listOf("newer", "g"), games.observeAll().first().map { it.id.value })
        assertEquals(GAME, games.get(GAME.id))

        games.rename(GAME.id, "Ann \"A\"", "Bo")
        val renamed = checkNotNull(games.get(GAME.id))
        assertEquals("[Event \"?\"]\n[White \"Ann \\\"A\\\"\"]\n[Black \"Bo\"]\n\n1. e4 e5 *", renamed.pgn)
        assertEquals(GAME.reviewJson, renamed.reviewJson)

        games.delete(GAME.id)
        assertNull(games.get(GAME.id))
    }

    @Test
    fun missingPgnTagsAreAdded() {
        assertEquals("[White \"A\"]\n\n1. e4 *", setPgnTag("1. e4 *", "White", "A"))
        assertEquals("[White \"A\"]\n[Black \"B\"]\n\n*", setPgnTag("[Black \"B\"]\n\n*", "White", "A"))
    }

    @Test
    fun timeControlsAreOrdered() = runBlocking {
        val controls = RoomTimeControlRepository(db)
        controls.save(BLITZ.copy(id = "a", order = 0))
        controls.save(BLITZ)
        controls.reorder(listOf("b", "a"))
        assertEquals(listOf(BLITZ.copy(order = 0), BLITZ.copy(id = "a", order = 1)), controls.observe().first())
        controls.delete("a")
        assertEquals(1, controls.observe().first().size)
    }

    @Test
    fun repertoireAndProgress() = runBlocking {
        val repertoire = RoomRepertoireRepository(db)
        repertoire.save(RepertoireEntry("fen", "old", 1))
        repertoire.save(RepertoireEntry("fen", "new", 2))
        assertEquals(listOf(RepertoireEntry("fen", "new", 2)), repertoire.observeAll().first())
        repertoire.delete("fen")
        assertEquals(emptyList(), repertoire.observeAll().first())

        val progress = RoomManualProgressRepository(db)
        progress.markSolved("l", "1")
        progress.markRead("l")
        progress.markSolved("l", "2")
        assertEquals(mapOf("l" to LessonProgress("l", true, setOf("1", "2"))), progress.observe().first())
    }

    @Test
    fun settingsRoundTrip() = runBlocking {
        val settings = settingsIn(folder.root, scope)
        assertEquals(AppSettings(), settings.settings.first())
        val changed = AppSettings(
            board = BoardSettings(themeId = "wood", showLegalMoves = false),
            gameplay = GameplaySettings(animationSpeed = AnimationSpeed.OFF),
            language = AppLanguage.FR,
            keepScreenOn = false,
        )
        settings.update { changed }
        assertEquals(changed, settings.settings.first())
    }
}
