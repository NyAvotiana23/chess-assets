@file:Suppress("UnusedParameter", "UnusedPrivateProperty")

package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.TournamentId

/** Validates commands against the current state and appends the resulting events. */
class TournamentService(
    private val repository: TournamentRepository,
    private val dutch: DutchPairingEngine,
    /** Epoch milliseconds. */
    private val clock: () -> Long,
) {
    suspend fun create(config: TournamentConfig): TournamentId = TODO("wave 2")

    suspend fun execute(id: TournamentId, command: TournamentCommand): CommandResult = TODO("wave 2")

    /** New draft with the same settings and players (PRD F2.33). */
    suspend fun duplicate(id: TournamentId): TournamentId = TODO("wave 2")

    /** Creates a tournament from a TRF file (PRD F2.32). @throws IllegalArgumentException */
    suspend fun importTrf(text: String): TournamentId = TODO("wave 2")
}
