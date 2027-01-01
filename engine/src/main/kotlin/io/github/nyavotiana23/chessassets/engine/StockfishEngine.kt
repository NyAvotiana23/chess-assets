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

/** The largest hash table offered: an eighth of the memory of the device. The engine is a process of its own, outside the app heap. */
fun maxHashMb(context: Context): Int {
    val info = ActivityManager.MemoryInfo()
    context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
    return (info.totalMem / (8 * 1024 * 1024)).toInt().coerceAtLeast(16)
}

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
            return UciEngine(process, Runtime.getRuntime().availableProcessors(), maxHashMb(context))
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
