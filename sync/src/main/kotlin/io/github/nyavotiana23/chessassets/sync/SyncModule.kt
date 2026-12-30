package io.github.nyavotiana23.chessassets.sync

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal interface SyncModule {
    @Binds
    @Singleton
    fun syncTransport(impl: NearbyTransport): SyncTransport
}
