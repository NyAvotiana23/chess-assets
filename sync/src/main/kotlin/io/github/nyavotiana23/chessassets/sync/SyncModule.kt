@file:Suppress("UnusedParameter")

package io.github.nyavotiana23.chessassets.sync

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Placeholder until the Nearby Connections transport exists. */
internal class StubSyncTransport @Inject constructor() : SyncTransport {
    override fun advertise(session: SessionInfo): Flow<TransportEvent> = TODO("wave 2")

    override fun connect(qr: QrPayload): Flow<TransportEvent> = TODO("wave 2")

    override suspend fun send(peer: PeerId, message: ByteArray): Unit = TODO("wave 2")

    override suspend fun disconnect(peer: PeerId): Unit = TODO("wave 2")
}

@Module
@InstallIn(SingletonComponent::class)
internal interface SyncModule {
    @Binds
    @Singleton
    fun syncTransport(impl: StubSyncTransport): SyncTransport
}
