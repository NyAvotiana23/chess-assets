package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Scoring
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PairingSystemId { SWISS_DUTCH, SWISS_BAKU, ROUND_ROBIN, DOUBLE_ROUND_ROBIN, KNOCKOUT }

/** FIDE C.07 tiebreaks (PRD F2.G). */
@Serializable
enum class TiebreakCode(val code: String) {
    DIRECT_ENCOUNTER("DE"),
    BUCHHOLZ("BH"),
    BUCHHOLZ_CUT_1("BH-C1"),
    BUCHHOLZ_CUT_2("BH-C2"),
    MEDIAN_BUCHHOLZ("BH-M1"),
    SONNEBORN_BERGER("SB"),
    KOYA("KS"),
    WINS("WIN"),
    GAMES_WON("WON"),
    GAMES_WITH_BLACK("BPG"),
    WINS_WITH_BLACK("BWG"),
    AVERAGE_OPPONENT_RATING("ARO"),
    PERFORMANCE_RATING("TPR"),
    PROGRESSIVE("PS"),
    ;

    companion object {
        fun defaultsFor(system: PairingSystemId): List<TiebreakCode> = when (system) {
            PairingSystemId.SWISS_DUTCH, PairingSystemId.SWISS_BAKU -> listOf(BUCHHOLZ_CUT_1, BUCHHOLZ, DIRECT_ENCOUNTER, WINS)
            PairingSystemId.ROUND_ROBIN, PairingSystemId.DOUBLE_ROUND_ROBIN -> listOf(DIRECT_ENCOUNTER, SONNEBORN_BERGER, WINS, KOYA)
            PairingSystemId.KNOCKOUT -> emptyList()
        }
    }
}

@Serializable
enum class ColorChoice { WHITE, BLACK, RANDOM }

/** One step of the knockout tiebreak sequence (PRD F2.37). */
@Serializable
sealed interface TiebreakStage {
    @Serializable
    @SerialName("games")
    data class Games(val games: Int, val minutes: Int, val incrementSeconds: Int) : TiebreakStage

    /** A draw qualifies Black. */
    @Serializable
    @SerialName("armageddon")
    data class Armageddon(
        val whiteMinutes: Int = 5,
        val blackMinutes: Int = 4,
        val incrementSeconds: Int = 2,
        val incrementFromMove: Int = 61,
    ) : TiebreakStage
}

@Serializable
data class KnockoutSettings(
    /** Games per match (1, 2 or 4). */
    val gamesPerMatch: Int = 2,
    /** Overrides for some rounds, by round number. */
    val gamesPerRound: Map<Int, Int> = emptyMap(),
    val tiebreakStages: List<TiebreakStage> = listOf(
        TiebreakStage.Games(2, 15, 10),
        TiebreakStage.Games(2, 10, 10),
        TiebreakStage.Games(2, 5, 3),
        TiebreakStage.Armageddon(),
    ),
    val thirdPlaceMatch: Boolean = false,
    /** Colour of the higher seed in game 1. */
    val higherSeedColor: ColorChoice = ColorChoice.WHITE,
) {
    fun gamesIn(round: Int): Int = gamesPerRound[round] ?: gamesPerMatch
}

@Serializable
data class TournamentConfig(
    val name: String = "",
    val location: String? = null,
    /** ISO dates, yyyy-MM-dd. */
    val startDate: String? = null,
    val endDate: String? = null,
    val arbiter: String? = null,
    val system: PairingSystemId = PairingSystemId.SWISS_DUTCH,
    /** Chosen by the arbiter for Swiss; computed from the players otherwise. */
    val rounds: Int = 5,
    val timeControlId: String? = null,
    val timeControlName: String? = null,
    /** The serialized `core.clock.TimeControl`, so custom controls travel with the tournament. */
    val timeControlJson: String? = null,
    val scoring: Scoring = Scoring(),
    val tiebreaks: List<TiebreakCode> = TiebreakCode.defaultsFor(system),
    val expectedPlayers: Int? = null,
    val topSeedColor: ColorChoice = ColorChoice.RANDOM,
    /** Swiss Baku only. */
    val acceleratedRounds: Int = 2,
    val knockout: KnockoutSettings = KnockoutSettings(),
)
