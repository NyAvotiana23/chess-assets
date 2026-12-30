package io.github.nyavotiana23.chessassets.core.clock

import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class TimeControlTest {
    @Test
    fun presetsHaveUniqueIdsAndSurviveJson() {
        assertEquals(13, TimeControlPresets.all.map { it.id }.toSet().size)
        TimeControlPresets.all.forEach {
            val json = Json.encodeToString(TimeControl.serializer(), it.control)
            assertEquals(it.control, Json.decodeFromString(TimeControl.serializer(), json))
        }
    }
}
