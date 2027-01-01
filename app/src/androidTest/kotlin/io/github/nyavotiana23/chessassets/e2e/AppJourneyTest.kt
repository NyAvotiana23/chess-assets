package io.github.nyavotiana23.chessassets.e2e

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.core.os.LocaleListCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nyavotiana23.chessassets.AppTest
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.TIMEOUT_MS
import java.io.File
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** What the user learns, chooses and keeps: manual, settings and backup (PRD F4, F10, F11). */
@RunWith(AndroidJUnit4::class)
class AppJourneyTest : AppTest() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** Answers the system file picker with one file: the picker is not part of the app. */
    private val picker = object : Instrumentation.ActivityMonitor() {
        private val file = File(instrumentation.targetContext.cacheDir, "backup.zip")

        override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? =
            if (intent.action == Intent.ACTION_CREATE_DOCUMENT || intent.action == Intent.ACTION_OPEN_DOCUMENT) {
                Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            } else {
                null
            }
    }

    /** Android keeps the language outside the data of the app. */
    @After
    fun systemLanguage() = rule.runOnUiThread { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }

    private fun openSettings(section: Int) {
        tap(R.string.home_settings)
        tap(section)
    }

    @Test
    fun aSolvedLessonIsMarkedAsCompleted() {
        openFromHome(R.string.home_manual)
        val lesson = hasText("King and queen") or hasText("Roi et dame")
        val list = hasScrollToIndexAction()
        await(list)
        rule.waitUntil("the lesson is listed", TIMEOUT_MS) { runCatching { rule.onNode(list).performScrollToNode(lesson) }.isSuccess }
        tap(lesson)

        awaitText(R.string.manual_open_analysis)
        rule.onNode(list).performScrollToNode(hasText(string(R.string.manual_exercise)))
        tap(hasContentDescription(string(R.string.board_square_piece, "h2", string(R.string.board_piece_white_queen))))
        tap(hasContentDescription(string(R.string.board_square_empty, "h8")))
        awaitText(R.string.manual_correct)
        // Text, diagram, exercise, then the end of the lesson.
        rule.onNode(list).performScrollToIndex(3)
        back()

        await(lesson and hasContentDescription(string(R.string.manual_status_done)))
    }

    @Test
    fun settingsAreKeptAndApplyToTheGame() {
        openSettings(R.string.settings_gameplay)
        tap(R.string.settings_confirm_moves)
        back()
        recreate()

        openFromHome(R.string.home_play)
        startLocalGame()
        move("e2", "e4")
        tap(R.string.play_confirm_move)
        awaitPiece("e4", R.string.board_piece_white_pawn)
    }

    @Test
    fun theLanguageChangesAtOnceAndIsKept() {
        openSettings(R.string.settings_app)
        tap(R.string.settings_french)
        await(hasText("Langue"))
        recreate()
        await(hasText("Langue"))
    }

    @Test
    fun aBackupRestoresADeletedGame() {
        instrumentation.addMonitor(picker)
        try {
            val game = hasText("Ann – Bob  0-1")
            playFoolsMate()
            back()
            openSettings(R.string.settings_data)
            tap(R.string.settings_export)
            awaitText(R.string.settings_exported)
            back()

            openFromHome(R.string.home_library)
            await(game)
            tap(R.string.action_more)
            tap(R.string.action_delete)
            awaitText(R.string.library_delete_question)
            tap(R.string.action_delete)
            awaitText(R.string.library_empty)
            back()

            openSettings(R.string.settings_data)
            tap(R.string.settings_import)
            tap(R.string.settings_replace)
            awaitText(R.string.settings_imported)
            back()
            openFromHome(R.string.home_library)
            await(game)
        } finally {
            instrumentation.removeMonitor(picker)
        }
    }
}
