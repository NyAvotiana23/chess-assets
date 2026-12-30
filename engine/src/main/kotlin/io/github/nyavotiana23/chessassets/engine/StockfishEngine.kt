@file:Suppress("UnusedParameter", "UnusedPrivateProperty")

package io.github.nyavotiana23.chessassets.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nyavotiana23.chessassets.core.chess.AnalysisInfo
import io.github.nyavotiana23.chessassets.core.chess.AnalysisRequest
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.EngineMove
import io.github.nyavotiana23.chessassets.core.chess.EngineOptions
import io.github.nyavotiana23.chessassets.core.chess.SearchRequest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Stockfish over UCI (ARCHITECTURE §6.6). */
@Singleton
class StockfishEngine @Inject constructor(@ApplicationContext private val context: Context) : ChessEngine {
    override fun analyse(request: AnalysisRequest): Flow<AnalysisInfo> = TODO("wave 2")

    override suspend fun bestMove(request: SearchRequest): EngineMove = TODO("wave 2")

    override suspend fun configure(options: EngineOptions): Unit = TODO("wave 2")
}
