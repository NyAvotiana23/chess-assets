package io.github.nyavotiana23.chessassets

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.nyavotiana23.chessassets.core.model.AppSettings
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.navigation.AppNavHost
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.designsystem.ChessAssetsTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(AppSettings())
            CompositionLocalProvider(LocalAppSettings provides settings) {
                ChessAssetsTheme(settings.theme) { AppNavHost() }
            }
        }
    }
}
