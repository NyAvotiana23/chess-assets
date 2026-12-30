package io.github.nyavotiana23.chessassets.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.core.chess.GameRepository
import io.github.nyavotiana23.chessassets.core.chess.OpeningBook
import io.github.nyavotiana23.chessassets.core.chess.RepertoireRepository
import io.github.nyavotiana23.chessassets.core.clock.TimeControlRepository
import io.github.nyavotiana23.chessassets.core.model.BackupRepository
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import io.github.nyavotiana23.chessassets.core.model.ManualProgressRepository
import io.github.nyavotiana23.chessassets.core.model.SettingsRepository
import io.github.nyavotiana23.chessassets.core.tournament.TournamentRepository
import io.github.nyavotiana23.chessassets.core.tournament.reduce
import io.github.nyavotiana23.chessassets.data.db.ChessAssetsDatabase
import javax.inject.Singleton

@Module(includes = [DataBindings::class])
@InstallIn(SingletonComponent::class)
internal object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): ChessAssetsDatabase =
        Room.databaseBuilder(context, ChessAssetsDatabase::class.java, "chess-assets.db").build()

    @Provides
    @Singleton
    fun tournaments(db: ChessAssetsDatabase, dispatchers: DispatcherProvider) = RoomTournamentRepository(db, dispatchers, ::reduce)

    @Provides
    fun tournamentRepository(impl: RoomTournamentRepository): TournamentRepository = impl

    @Provides
    @Singleton
    fun settingsRepository(@ApplicationContext context: Context): SettingsRepository =
        DataStoreSettingsRepository(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") })

    @Provides
    @Singleton
    fun backupRepository(
        db: ChessAssetsDatabase,
        tournaments: RoomTournamentRepository,
        settings: SettingsRepository,
        dispatchers: DispatcherProvider,
    ): BackupRepository = ZipBackupRepository(db, tournaments, settings, dispatchers)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface DataBindings {
    @Binds
    fun gameRepository(impl: RoomGameRepository): GameRepository

    @Binds
    fun timeControlRepository(impl: RoomTimeControlRepository): TimeControlRepository

    @Binds
    fun openingBook(impl: SqliteOpeningBook): OpeningBook

    @Binds
    fun repertoireRepository(impl: RoomRepertoireRepository): RepertoireRepository

    @Binds
    fun manualProgressRepository(impl: RoomManualProgressRepository): ManualProgressRepository
}
