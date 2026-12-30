package io.github.nyavotiana23.chessassets.engine

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine

@Module
@InstallIn(SingletonComponent::class)
internal interface EngineModule {
    @Binds
    fun chessEngine(impl: StockfishEngine): ChessEngine
}
