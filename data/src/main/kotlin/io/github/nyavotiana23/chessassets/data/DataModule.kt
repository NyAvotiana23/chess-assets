package io.github.nyavotiana23.chessassets.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.model.BackupRepository
import io.github.nyavotiana23.chessassets.core.model.ManualProgressRepository
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal interface DataModule {
    @Binds
    @Singleton
    fun settingsRepository(impl: StubSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    fun gameRepository(impl: StubGameRepository): GameRepository

    @Binds
    @Singleton
    fun tournamentRepository(impl: StubTournamentRepository): TournamentRepository

    @Binds
    @Singleton
    fun timeControlRepository(impl: StubTimeControlRepository): TimeControlRepository

    @Binds
    @Singleton
    fun openingBook(impl: StubOpeningBook): OpeningBook

    @Binds
    @Singleton
    fun repertoireRepository(impl: StubRepertoireRepository): RepertoireRepository

    @Binds
    @Singleton
    fun manualProgressRepository(impl: StubManualProgressRepository): ManualProgressRepository

    @Binds
    @Singleton
    fun backupRepository(impl: StubBackupRepository): BackupRepository
}
