package io.github.nyavotiana23.chessassets.feature.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.AppLanguage
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.BackupRepository
import io.github.nyavotiana23.chessassets.core.model.ImportMode
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    /** A backup file was chosen: ask whether to merge or replace. */
    val confirmImport: Boolean = false,
    /** An export or an import is running. */
    val busy: Boolean = false,
)

sealed interface SettingsAction {
    data class Update(val change: (AppSettings) -> AppSettings) : SettingsAction

    /** [open] gives the stream of the file the user created. */
    data class Export(val open: () -> OutputStream?) : SettingsAction

    data class ImportPicked(val open: () -> InputStream?) : SettingsAction

    data class Import(val mode: ImportMode) : SettingsAction

    data object CancelImport : SettingsAction
}

sealed interface SettingsEffect {
    data class Message(@param:StringRes val text: Int) : SettingsEffect

    /** The imported settings may carry another language. */
    data class ApplyLanguage(val language: AppLanguage) : SettingsEffect
}

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repository: SettingsRepository, private val backup: BackupRepository) :
    ViewModel() {
    private var source: (() -> InputStream?)? = null

    private val mutableState = MutableStateFlow(SettingsUiState())
    val state = mutableState.asStateFlow()

    private val effectChannel = Channel<SettingsEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch { repository.settings.collect { s -> mutableState.update { it.copy(settings = s) } } }
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.Update -> viewModelScope.launch { repository.update(action.change) }
            is SettingsAction.Export -> transfer(R.string.settings_exported, R.string.settings_export_failed) {
                checkNotNull(action.open()).use { backup.export(it) }
            }
            is SettingsAction.ImportPicked -> {
                source = action.open
                mutableState.update { it.copy(confirmImport = true) }
            }
            is SettingsAction.Import -> {
                val open = source ?: return
                mutableState.update { it.copy(confirmImport = false) }
                transfer(R.string.settings_imported, R.string.settings_import_failed) {
                    checkNotNull(open()).use { backup.import(it, action.mode) }
                    if (action.mode == ImportMode.REPLACE) {
                        effectChannel.send(SettingsEffect.ApplyLanguage(repository.settings.first().language))
                    }
                }
            }
            SettingsAction.CancelImport -> {
                source = null
                mutableState.update { it.copy(confirmImport = false) }
            }
        }
    }

    private fun transfer(@StringRes done: Int, @StringRes failed: Int, work: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            // Any failure (unreadable file, wrong format, full disk) is reported; the repository leaves data as it was.
            val result = runCatching { work() }
            result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            mutableState.update { it.copy(busy = false) }
            effectChannel.send(SettingsEffect.Message(if (result.isSuccess) done else failed))
        }
    }
}
