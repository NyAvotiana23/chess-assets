package io.github.nyavotiana23.chessassets

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.EngineOptions
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

@HiltAndroidApp
class ChessAssetsApp : Application() {
    @Inject
    lateinit var engine: ChessEngine

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var dispatchers: DispatcherProvider

    override fun onCreate() {
        super.onCreate()
        // The one place that applies the engine settings; every search uses them (PRD F10.4).
        settings.settings
            .map { it.engine }
            .distinctUntilChanged()
            .onEach { engine.configure(EngineOptions(it.threads ?: defaultEngineThreads(), it.hashMb)) }
            .launchIn(CoroutineScope(SupervisorJob() + dispatchers.default))
    }
}

/** One core is left to the interface. */
fun defaultEngineThreads(): Int = (Runtime.getRuntime().availableProcessors() - 1).coerceAtLeast(1)
