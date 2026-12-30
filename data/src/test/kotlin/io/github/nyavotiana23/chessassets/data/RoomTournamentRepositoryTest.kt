package io.github.nyavotiana23.chessassets.data

import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.reduce
import io.github.nyavotiana23.chessassets.core.tournament.replay
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomTournamentRepositoryTest {
    private val db = memoryDatabase()
    private val repository = RoomTournamentRepository(db, TestDispatchers, ::fakeReduce)
    private val id = TournamentId("t")

    @After
    fun close() = db.close()

    @Test
    fun snapshotPlusLaterEventsEqualsReplay() = runBlocking {
        val log = eventLog(45)
        log.chunked(7).forEach { repository.append(id, it) }

        val row = checkNotNull(db.tournaments().get(id.value))
        assertEquals(42L, row.snapshotSeq) // every 20 events at least, at the end of the append that crossed it
        assertEquals(
            log.fold(io.github.nyavotiana23.chessassets.core.tournament.TournamentState(id), ::fakeReduce),
            repository.observe(id).first(),
        )
        assertEquals(log, repository.events(id))
        assertEquals(log.drop(40), repository.events(id, afterSeq = 40))

        val summary = repository.observeAll().first().single()
        assertEquals("Open" to 44, summary.name to summary.playerCount)
        assertEquals(45L, summary.updatedAt)
    }

    @Test
    fun anOutOfOrderEventWritesNothing() = runBlocking<Unit> {
        val log = eventLog(5)
        repository.append(id, log.take(2))

        assertFailsWith<IllegalStateException> { repository.append(id, listOf(log[2], log[4])) }
        assertFailsWith<IllegalStateException> { repository.append(TournamentId("new"), listOf(log[1])) }

        assertEquals(log.take(2), repository.events(id))
        assertEquals(1, repository.observeAll().first().size)
    }

    @Test
    fun archiveAndDelete() = runBlocking {
        repository.append(id, eventLog(3))
        repository.setArchived(id, true)
        repository.append(id, eventLog(4).drop(3))
        assertEquals(true, repository.observeAll().first().single().archived)

        repository.delete(id)
        assertNull(repository.observe(id).first())
        assertEquals(emptyList(), repository.events(id))
    }

    @Ignore("needs wave 2B reducer")
    @Test
    fun loadedStateEqualsDomainReplay() = runBlocking {
        val real = RoomTournamentRepository(db, TestDispatchers, ::reduce)
        real.append(id, eventLog(30))
        assertEquals(replay(id, eventLog(30)), real.observe(id).first())
    }
}
