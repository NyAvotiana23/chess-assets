package io.github.nyavotiana23.chessassets.core.model

import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class ScoreTest {
    @Test
    fun displaysHalfPoints() {
        assertEquals(listOf("0", "½", "1", "1½", "-½"), listOf(0, 1, 2, 3, -1).map { Score(it).display() })
    }

    @Test
    fun addsAndRounds() {
        assertEquals(Score(3), Score.fromPoints(1.0) + Score.HALF)
        assertEquals(Score(4), listOf(Score.ONE, Score.HALF, Score.HALF).total())
    }

    @Test
    fun forfeitWinAndByesFollowTheDefaults() {
        val scoring = Scoring(win = Score(6), draw = Score(2))
        assertEquals(Score(6), scoring.pairingBye)
        assertEquals(Score(2), scoring.requestedBye)
        assertEquals(Score(6), scoring.forfeitWin)
    }
}
