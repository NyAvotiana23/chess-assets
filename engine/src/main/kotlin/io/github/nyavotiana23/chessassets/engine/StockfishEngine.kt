package io.github.nyavotiana23.chessassets.engine

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Stockfish over UCI (ARCHITECTURE §6.6). The binary is packaged as a native library so that it can be executed. */
@Singleton
class StockfishEngine private constructor(engine: ChessEngine) : ChessEngine by engine {
    @Inject
    constructor(@ApplicationContext context: Context) : this(create(context))

    private companion object {
        fun create(context: Context): ChessEngine {
            val binary = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
            val process = StockfishProcess(
                spawn = { ProcessBuilder(binary.path).redirectErrorStream(true).start() },
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            )
            context.registerComponentCallbacks(TrimCallbacks(process))
            val memory = context.getSystemService(ActivityManager::class.java).memoryClass
            return UciEngine(process, Runtime.getRuntime().availableProcessors(), (memory / 4).coerceAtLeast(1))
        }
    }

    private class TrimCallbacks(private val process: StockfishProcess) : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) process.trim()
        }

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = process.trim()

        override fun onConfigurationChanged(newConfig: Configuration) = Unit
    }
}
