package io.github.nyavotiana23.chessassets.core.model

import kotlinx.coroutines.CoroutineDispatcher

/** Injected dispatchers so tests can use a test dispatcher. */
interface DispatcherProvider {
    val main: CoroutineDispatcher
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
}
