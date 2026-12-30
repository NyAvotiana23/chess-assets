package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.model.TournamentId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class QrPayloadTest {
    @Test
    fun roundTripsAndRejectsForeignCodes() {
        val payload = QrPayload("Arbiter & phone", "a+b/c=", TournamentId("t1"))
        assertEquals(payload, QrPayload.parse(payload.format()))
        assertNull(QrPayload.parse("https://example.org"))
        assertNull(QrPayload.parse("chessassets://join?v=2&e=a&t=b"))
        assertNull(QrPayload.parse("chessassets://join?v=1&e=%zz&t=b"))
    }

    @Test
    fun messagesRoundTrip() {
        val message = SyncMessage.Ack(42)
        assertEquals(message, SyncMessage.decode(SyncMessage.encode(message)))
    }
}
