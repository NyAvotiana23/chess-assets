package io.github.nyavotiana23.chessassets.feature.settings

import app.cash.turbine.test
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.BackupRepository
import io.github.nyavotiana23.chessassets.core.model.ImportMode
import io.github.nyavotiana23.chessassets.feature.local.FakeSettings
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val backup = object : BackupRepository {
        override suspend fun export(output: OutputStream) = Unit

        override suspend fun import(input: InputStream, mode: ImportMode) = require(input.read() >= 0) { "empty" }
    }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a bad file is reported`() = runTest {
        val vm = SettingsViewModel(FakeSettings(), backup)
        vm.effects.test {
            vm.onAction(SettingsAction.ImportPicked { ByteArray(0).inputStream() })
            vm.onAction(SettingsAction.Import(ImportMode.MERGE))
            assertEquals(SettingsEffect.Message(R.string.settings_import_failed), awaitItem())
        }
    }

    @Test
    fun `colours and notices`() {
        assertEquals(0xF0D9B5L, parseHex("#f0d9b5"))
        assertNull(parseHex("#12345"))
        assertEquals(listOf("Set · Author"), plainText("| Set | Author |\n|---|---|"))
    }

    /** The app shows its own copies of these files. */
    @Test
    fun `license assets match the repository`() {
        fun text(path: String) = File(path).readText().replace("\r\n", "\n")
        assertEquals(text("../THIRD_PARTY_NOTICES.md"), text("src/main/assets/licenses/THIRD_PARTY_NOTICES.md"))
        assertEquals(text("../LICENSE"), text("src/main/assets/licenses/GPL-3.0.txt"))
    }
}
