package io.github.nyavotiana23.chessassets.core.tournament

import io.github.nyavotiana23.chessassets.core.model.Gender
import io.github.nyavotiana23.chessassets.core.model.Player
import io.github.nyavotiana23.chessassets.core.model.PlayerId
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import kotlin.test.assertEquals
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class EventSerializationTest {
    @Test
    fun eventsAndSnapshotsSurviveJson() {
        val player = Player(PlayerId("p1"), "Doe", "Jane", Gender.FEMALE, rating = 1500)
        val events = listOf(
            TournamentEvent.TournamentCreated(1, 10, TournamentConfig(name = "Open")),
            TournamentEvent.PlayerAdded(2, 11, player),
            TournamentEvent.TournamentFinished(3, 12),
        )
        val serializer = ListSerializer(TournamentEvent.serializer())
        assertEquals(events, Json.decodeFromString(serializer, Json.encodeToString(serializer, events)))

        val state = TournamentState(TournamentId("t"), players = mapOf(player.id to player), auditLog = events)
        val json = Json.encodeToString(TournamentState.serializer(), state)
        assertEquals(state, Json.decodeFromString(TournamentState.serializer(), json))
    }
}
