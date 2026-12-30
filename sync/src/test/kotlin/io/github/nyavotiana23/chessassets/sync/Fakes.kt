package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.SavedGame
import io.github.nyavotiana23.chessassets.core.model.GameId
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.TournamentEvent
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentState
import io.github.nyavotiana23.chessassets.core.tournament.TournamentSummary
import io.github.nyavotiana23.chessassets.core.tournament.replay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** In-memory radio: hosts advertise by endpoint name, guests connect to it. */
class FakeRadio {
    private class Node(val id: PeerId) {
        val inbox = Channel<TransportEvent>(Channel.UNLIMITED)
        val links = mutableMapOf<PeerId, Node>()
    }

    private val hosts = mutableMapOf<String, Node>()
    private var next = 0

    inner class Phone(val name: String) : SyncTransport {
        private var node: Node? = null

        override fun advertise(session: SessionInfo): Flow<TransportEvent> = flow {
            val self = Node(PeerId("host-${next++}")).also { node = it }
            hosts[session.endpointName] = self
            try {
                for (event in self.inbox) emit(event)
            } finally {
                hosts.remove(session.endpointName)
                close(self)
            }
        }

        override fun connect(qr: QrPayload): Flow<TransportEvent> = flow {
            val self = Node(PeerId("$name-${next++}")).also { node = it }
            dial(qr)
            try {
                for (event in self.inbox) emit(event)
            } finally {
                close(self)
            }
        }

        /** What the reconnect loop of the real transport does. */
        fun dial(qr: QrPayload) {
            val self = node!!
            val host = hosts.getValue(qr.endpointName)
            self.links[host.id] = host
            host.links[self.id] = self
            // The host must know the guest before the guest's first message.
            host.inbox.trySend(TransportEvent.Connected(self.id, name))
            self.inbox.trySend(TransportEvent.Connected(host.id, "host"))
        }

        /** The radio link drops; both sides are told. */
        fun drop() {
            val self = node!!
            self.links.values.toList().forEach { cut(self, it) }
        }

        override suspend fun send(peer: PeerId, message: ByteArray) {
            val self = node!!
            val target = checkNotNull(self.links[peer]) { "not connected" }
            target.inbox.trySend(TransportEvent.Received(self.id, message))
        }

        override suspend fun disconnect(peer: PeerId) {
            val self = node!!
            self.links[peer]?.let { cut(self, it) }
        }
    }

    private fun cut(a: Node, b: Node) {
        a.links.remove(b.id)
        b.links.remove(a.id)
        a.inbox.trySend(TransportEvent.Disconnected(b.id))
        b.inbox.trySend(TransportEvent.Disconnected(a.id))
    }

    private fun close(node: Node) = node.links.values.toList().forEach { cut(node, it) }
}

class FakeTournaments : TournamentRepository {
    private val logs = MutableStateFlow(emptyMap<TournamentId, List<TournamentEvent>>())

    override fun observeAll(): Flow<List<TournamentSummary>> = logs.map { emptyList() }

    override fun observe(id: TournamentId): Flow<TournamentState?> = logs.map { all -> all[id]?.let { replay(id, it) } }

    override suspend fun append(id: TournamentId, events: List<TournamentEvent>) {
        val log = logs.value[id].orEmpty()
        events.forEachIndexed { index, event -> check(event.seq == log.size + index + 1L) }
        if (events.isNotEmpty()) logs.value += id to log + events
    }

    override suspend fun events(id: TournamentId, afterSeq: Long): List<TournamentEvent> =
        logs.value[id].orEmpty().filter { it.seq > afterSeq }

    override suspend fun delete(id: TournamentId) {
        logs.value -= id
    }

    override suspend fun setArchived(id: TournamentId, archived: Boolean) = Unit
}

class FakeGames : GameRepository {
    val saved = MutableStateFlow(emptyList<SavedGame>())

    override fun observeAll(): Flow<List<SavedGame>> = saved

    override suspend fun get(id: GameId) = saved.value.find { it.id == id }

    override suspend fun save(game: SavedGame) {
        saved.value += game
    }

    override suspend fun delete(id: GameId) = Unit

    override suspend fun rename(id: GameId, white: String, black: String) = Unit
}
