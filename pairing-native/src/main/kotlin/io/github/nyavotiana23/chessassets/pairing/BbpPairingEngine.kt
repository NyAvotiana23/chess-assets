@file:Suppress("UnusedParameter", "UnusedPrivateProperty")

package io.github.nyavotiana23.chessassets.pairing

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nyavotiana23.chessassets.core.tournament.DutchPairingEngine
import javax.inject.Inject
import javax.inject.Singleton

/** bbpPairings run as a child process (ARCHITECTURE §6.7). */
@Singleton
class BbpPairingEngine @Inject constructor(@ApplicationContext private val context: Context) : DutchPairingEngine {
    override suspend fun pair(trf: String): String = TODO("wave 2")
}
