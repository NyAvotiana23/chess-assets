package io.github.nyavotiana23.chessassets.di

import android.os.SystemClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.core.chess.BotPlayer
import io.github.nyavotiana23.chessassets.core.chess.ChessEngine
import io.github.nyavotiana23.chessassets.core.chess.GameReviewService
import io.github.nyavotiana23.chessassets.core.clock.TimeSource
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.tournament.DutchPairingEngine
import io.github.nyavotiana23.chessassets.core.tournament.StandingsCalculator
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentService
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Binds the pure-Kotlin services. The ports are bound by the module that implements them. */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun dispatchers(): DispatcherProvider = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Main
        override val io: CoroutineDispatcher = Dispatchers.IO
        override val default: CoroutineDispatcher = Dispatchers.Default
    }

    /** elapsedRealtime, unlike System.nanoTime, keeps counting while the device sleeps. */
    @Provides
    fun timeSource(): TimeSource = TimeSource { SystemClock.elapsedRealtimeNanos() }

    @Provides
    @Singleton
    fun tournamentService(repository: TournamentRepository, dutch: DutchPairingEngine): TournamentService =
        TournamentService(repository, dutch, System::currentTimeMillis)

    @Provides
    fun standingsCalculator(): StandingsCalculator = StandingsCalculator()

    @Provides
    fun gameReviewService(engine: ChessEngine): GameReviewService = GameReviewService(engine)

    @Provides
    fun botPlayer(engine: ChessEngine): BotPlayer = BotPlayer(engine)
}
