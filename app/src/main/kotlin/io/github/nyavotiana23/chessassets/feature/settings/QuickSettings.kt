package io.github.nyavotiana23.chessassets.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.nyavotiana23.chessassets.R
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.designsystem.Spacing

/** Opens the quick settings over a board screen, which follows the changes behind the sheet (PRD F10). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSettingsButton(onAllSettings: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton({ open = true }) { Icon(Icons.Rounded.Tune, stringResource(R.string.settings_quick)) }
    if (!open) return
    val viewModel: SettingsViewModel = hiltViewModel()
    ModalBottomSheet({ open = false }) {
        QuickSettings(LocalAppSettings.current, viewModel::onAction) {
            open = false
            onAllSettings()
        }
    }
}

@Composable
private fun QuickSettings(settings: AppSettings, onAction: (SettingsAction) -> Unit, onAllSettings: () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = Spacing.m)) {
        BoardThemeChoice(settings.board, onAction)
        PieceSetStrip(settings.board, onAction)
        CoordinatesChoice(settings.board, onAction)
        LegalMovesToggle(settings.board, onAction)
        VolumeSlider(settings.sound, onAction)
        ActionRow(R.string.settings_all, onAllSettings)
    }
}
