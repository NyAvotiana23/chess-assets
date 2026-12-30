package io.github.nyavotiana23.chessassets.sync

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val SERVICE_ID = "io.github.nyavotiana23.chessassets.sync"
private const val MAX_MESSAGE_BYTES = 8 * 1024 * 1024
private const val RETRY_DELAY_MS = 2_000L

/** Google Nearby Connections, star topology (PRD F3.3). Deliberately thin: the protocol is elsewhere. */
internal class NearbyTransport @Inject constructor(@ApplicationContext private val context: Context) : SyncTransport {
    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }

    override fun advertise(session: SessionInfo): Flow<TransportEvent> = callbackFlow {
        if (!checkPlayServices()) return@callbackFlow
        val link = Link(this)
        val options = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_STAR).build()
        client.startAdvertising(session.endpointName, SERVICE_ID, link.callback(), options)
            .addOnFailureListener { fail(it) }
        awaitClose {
            client.stopAdvertising()
            link.close()
        }
    }.buffer(Channel.UNLIMITED)

    override fun connect(qr: QrPayload): Flow<TransportEvent> = callbackFlow {
        if (!checkPlayServices()) return@callbackFlow
        lateinit var discover: () -> Unit
        // After a loss or a failed attempt, look for the host again (PRD F3.6).
        val link = Link(this) {
            launch {
                delay(RETRY_DELAY_MS)
                discover()
            }
        }
        val found = object : EndpointDiscoveryCallback() {
            override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
                if (info.endpointName != qr.endpointName) return
                client.stopDiscovery()
                client.requestConnection(android.os.Build.MODEL, endpointId, link.callback())
                    .addOnFailureListener { link.retry() }
            }

            override fun onEndpointLost(endpointId: String) = Unit
        }
        discover = {
            client.stopDiscovery()
            val options = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_STAR).build()
            client.startDiscovery(SERVICE_ID, found, options).addOnFailureListener { fail(it) }
        }
        discover()
        awaitClose {
            client.stopDiscovery()
            link.close()
        }
    }.buffer(Channel.UNLIMITED)

    override suspend fun send(peer: PeerId, message: ByteArray) {
        val payload = if (message.size <= ConnectionsClient.MAX_BYTES_DATA_SIZE) {
            Payload.fromBytes(message)
        } else {
            Payload.fromStream(message.inputStream())
        }
        client.sendPayload(peer.value, payload).await()
    }

    override suspend fun disconnect(peer: PeerId) = client.disconnectFromEndpoint(peer.value)

    private suspend fun ProducerScope<TransportEvent>.checkPlayServices(): Boolean {
        val available = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        if (!available) {
            send(TransportEvent.Failed(TransportEvent.NO_PLAY_SERVICES))
            close()
        }
        return available
    }

    private fun ProducerScope<TransportEvent>.fail(error: Exception) {
        trySend(TransportEvent.Failed(error.message.orEmpty()))
    }

    /** The connections of one advertise or connect call. */
    private inner class Link(private val events: ProducerScope<TransportEvent>, val retry: () -> Unit = {}) {
        // One queue per peer keeps the order when a large (stream) message is followed by a small one.
        private val inboxes = mutableMapOf<String, Channel<Payload>>()
        private val names = mutableMapOf<String, String>()

        fun callback() = object : ConnectionLifecycleCallback() {
            override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
                // The token is checked on the first message (PRD F3.9).
                names[endpointId] = info.endpointName
                // Queued from now on: the other side may send before this one hears the connection is up.
                inboxes[endpointId] = Channel(Channel.UNLIMITED)
                client.acceptConnection(endpointId, payloads)
            }

            override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
                if (!resolution.status.isSuccess) {
                    inboxes.remove(endpointId)?.close()
                    return retry()
                }
                events.trySend(TransportEvent.Connected(PeerId(endpointId), names[endpointId].orEmpty()))
                inboxes[endpointId]?.let { deliver(endpointId, it) }
            }

            override fun onDisconnected(endpointId: String) {
                inboxes.remove(endpointId)?.close()
                events.trySend(TransportEvent.Disconnected(PeerId(endpointId)))
                retry()
            }
        }

        private val payloads = object : PayloadCallback() {
            override fun onPayloadReceived(endpointId: String, payload: Payload) {
                inboxes[endpointId]?.trySend(payload)
            }

            override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
        }

        private fun deliver(endpointId: String, queue: Channel<Payload>) {
            events.launch(Dispatchers.IO) {
                for (payload in queue) {
                    val bytes = when (payload.type) {
                        Payload.Type.BYTES -> payload.asBytes()
                        Payload.Type.STREAM -> payload.asStream()?.asInputStream()?.let(::readLimited)
                        else -> null
                    } ?: continue
                    events.trySend(TransportEvent.Received(PeerId(endpointId), bytes))
                }
            }
        }

        fun close() {
            inboxes.values.forEach { it.close() }
            inboxes.clear()
            client.stopAllEndpoints()
        }
    }

    private fun readLimited(stream: InputStream): ByteArray? = try {
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
            var read = input.read(chunk)
            while (read >= 0 && out.size() <= MAX_MESSAGE_BYTES) {
                out.write(chunk, 0, read)
                read = input.read(chunk)
            }
            out.toByteArray().takeIf { it.size <= MAX_MESSAGE_BYTES }
        }
    } catch (@Suppress("SwallowedException") e: IOException) {
        // The transfer was cut; the next connection resynchronises.
        null
    }
}
