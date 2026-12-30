package io.github.nyavotiana23.chessassets.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        TournamentEntity::class,
        TournamentEventEntity::class,
        GameEntity::class,
        GameReviewEntity::class,
        TimeControlEntity::class,
        RepertoireEntity::class,
        ManualProgressEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
internal abstract class ChessAssetsDatabase : RoomDatabase() {
    abstract fun tournaments(): TournamentDao

    abstract fun games(): GameDao

    abstract fun library(): LibraryDao
}
