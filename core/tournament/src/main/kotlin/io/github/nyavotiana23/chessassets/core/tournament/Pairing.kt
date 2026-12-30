package io.github.nyavotiana23.chessassets.core.tournament

sealed interface PairingOutcome {
    /** The next round, or all rounds for round robin; [knockoutMatches] is set when a bracket is generated. */
    data class Paired(val rounds: List<Round>, val knockoutMatches: List<KnockoutMatch> = emptyList()) : PairingOutcome

    data class Failed(val error: DomainError) : PairingOutcome
}

/** One implementation per system (ARCHITECTURE §6.4). */
interface PairingSystem {
    val id: PairingSystemId

    suspend fun pair(state: TournamentState): PairingOutcome
}

/** Port to bbpPairings, implemented in `:pairing-native`. */
interface DutchPairingEngine {
    /**
     * Pairs the next round of the TRF file [trf] and returns bbpPairings' output text.
     * @throws PairingError
     */
    suspend fun pair(trf: String): String
}

class PairingError(message: String, cause: Throwable? = null) : Exception(message, cause)
