package io.github.nyavotiana23.chessassets.pairing

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nyavotiana23.chessassets.core.tournament.DutchPairingEngine
import io.github.nyavotiana23.chessassets.core.tournament.ProcessDutchPairingEngine
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** bbpPairings run as a child process (ARCHITECTURE §6.7). */
@Singleton
class BbpPairingEngine @Inject constructor(@ApplicationContext private val context: Context) : DutchPairingEngine {
    private val engine by lazy {
        ProcessDutchPairingEngine(File(context.applicationInfo.nativeLibraryDir, "libbbppairings.so"), context.cacheDir)
    }

    override suspend fun pair(trf: String): String = engine.pair(trf)
}
