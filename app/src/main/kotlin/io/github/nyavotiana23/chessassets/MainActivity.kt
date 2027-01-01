package io.github.nyavotiana23.chessassets

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.navigation.AppNavHost
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val stored = settingsRepository.settings.stateIn(lifecycleScope, SharingStarted.Eagerly, null)
        // Until the settings are read, drawing would flash the default theme.
        splash.setKeepOnScreenCondition { stored.value == null }
        enableEdgeToEdge()
        setContent {
            val current by stored.collectAsStateWithLifecycle()
            val settings = current ?: return@setContent
            CompositionLocalProvider(LocalAppSettings provides settings) {
                ChessAssetsTheme(settings.theme) { AppNavHost() }
            }
        }
    }
}
