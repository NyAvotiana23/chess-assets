package io.github.nyavotiana23.chessassets.feature.openings

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.data.SqliteOpeningBook

/** For each UCI move from a position, the number of named openings going through it. */
fun interface LineCounts {
    suspend fun of(key: Long): Map<String, Int>
}

@Module
@InstallIn(SingletonComponent::class)
object OpeningsModule {
    @Provides
    fun lineCounts(book: SqliteOpeningBook) = LineCounts(book::lineCounts)
}
