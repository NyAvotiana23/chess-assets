package io.github.nyavotiana23.chessassets.pairing

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.core.tournament.DutchPairingEngine

@Module
@InstallIn(SingletonComponent::class)
internal interface PairingModule {
    @Binds
    fun dutchPairingEngine(impl: BbpPairingEngine): DutchPairingEngine
}
