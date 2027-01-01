package io.github.nyavotiana23.chessassets.sync

import android.os.Build
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.model.GameResult
import io.github.nyavotiana23.chessassets.core.model.TournamentId
import io.github.nyavotiana23.chessassets.core.tournament.GameSlot
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import io.github.nyavotiana23.chessassets.core.tournament.replay
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The one sync session of the app. It outlives the screens, so the tournament screen can read [state]
 * and, on a deputy's phone, call [proposeResult] instead of writing a result itself.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SyncSession internal constructor(
    private val transport: SyncTransport,
    private val tournaments: TournamentRepository,
    private val service: TournamentService,
    private val games: GameRepository,
    private val scope: CoroutineScope,
    deviceModel: String,
) {
    @Inject
    constructor(
        transport: SyncTransport,
        tournaments: TournamentRepository,
        service: TournamentService,
        games: GameRepository,
    ) : this(transport, tournaments, service, games, CoroutineScope(SupervisorJob() + Dispatchers.Default), Build.MODEL)

    // Tells two phones of the same model apart, and recognises this one when it reconnects.
    private val deviceName = "$deviceModel ${randomHex(2)}"
    private val endpoint = MutableStateFlow<SyncEndpoint?>(null)
    private var job: Job? = null

    val state: StateFlow<SyncState> = endpoint
        .flatMapLatest { it?.state ?: flowOf(SyncState()) }
        .stateIn(scope, SharingStarted.Eagerly, SyncState())

    /** Shares a tournament (PRD F3.2). Keeps the current code if this tournament is already shared. */
    fun host(id: TournamentId, sessionName: String) {
        val current = endpoint.value?.state?.value
        if (current?.role == SyncRole.HOST && current.tournamentId == id && current.status != LinkStatus.FAILED) return
        start(SyncHost(transport, tournaments, service, games, newQr(sessionName, id), sessionName))
    }

    /** Sends games to every phone that scans the code (PRD F3.8). */
    fun shareGames(pgn: String, sessionName: String) =
        start(SyncHost(transport, tournaments, service, games, newQr(sessionName, null), sessionName, pgn))

    fun join(qr: QrPayload) = start(
        SyncGuest(transport, tournaments, games, qr, deviceName) { id ->
            scope.launch { host(id, nameOf(id)) }
        },
    )

    /** A guest holding a full copy replaces a lost host (PRD F3.7); the others scan the new code. */
    fun takeOver() {
        val current = endpoint.value?.state?.value ?: return
        val id = current.tournamentId ?: return
        if (current.role != SyncRole.GUEST || !current.synced) return
        scope.launch { host(id, nameOf(id)) }
    }

    fun stop() = start(null)

    fun accept(peer: PeerId, role: GuestRole) = onHost { accept(peer, role) }

    fun reject(peer: PeerId) = onHost { reject(peer) }

    fun setAutoAccept(peer: PeerId, on: Boolean) = onHost { setAutoAccept(peer, on) }

    fun decide(proposal: Proposal, accept: Boolean) = onHost { decide(proposal, accept) }

    fun resend(peer: PeerId) = onHost { resend(peer) }

    fun handover(peer: PeerId) = onHost {
        if (handover(peer) && endpoint.value === this) stop()
    }

    /** Sends a result to the host for approval. False unless connected as a deputy. */
    suspend fun proposeResult(game: GameSlot, result: GameResult): Boolean = (endpoint.value as? SyncGuest)?.propose(game, result) ?: false

    @Synchronized
    private fun start(next: SyncEndpoint?) {
        val previous = job
        previous?.cancel()
        endpoint.value = next
        job = next?.let {
            scope.launch {
                // The radio of the previous session must be released first.
                previous?.cancelAndJoin()
                it.run()
            }
        }
    }

    private fun onHost(block: suspend SyncHost.() -> Unit) {
        val host = endpoint.value as? SyncHost ?: return
        scope.launch { host.block() }
    }

    private suspend fun nameOf(id: TournamentId) = replay(id, tournaments.events(id)).config.name

    private fun newQr(sessionName: String, id: TournamentId?) =
        QrPayload("${sessionName.take(MAX_NAME)} ${randomHex(2)}", randomHex(TOKEN_BYTES), id)

    private companion object {
        const val MAX_NAME = 40
        const val TOKEN_BYTES = 16
        val random = SecureRandom()

        fun randomHex(bytes: Int) = ByteArray(bytes).also(random::nextBytes).joinToString("") { "%02x".format(it) }
    }
}
