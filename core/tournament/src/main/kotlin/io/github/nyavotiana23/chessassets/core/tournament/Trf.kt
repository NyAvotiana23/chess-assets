@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Player

object TrfWriter {
    /** TRF-2026, for bbpPairings and for export. */
    fun write(state: TournamentState): String = TODO("wave 2")
}

/** A tournament read from a TRF file; [players] are in starting rank order. */
data class TrfImport(val config: TournamentConfig, val players: List<Player>, val rounds: List<Round>)

object TrfReader {
    /** @throws IllegalArgumentException when the file cannot be read. */
    fun read(text: String): TrfImport = TODO("wave 2")
}
