package io.github.nyavotiana23.chessassets.core.model

import kotlinx.coroutines.flow.Flow

data class LessonProgress(val lessonId: String, val read: Boolean, val solvedExercises: Set<String>)

/** Progress through the rules manual (PRD F4.5). Implemented in `:data`. */
interface ManualProgressRepository {
    fun observe(): Flow<Map<String, LessonProgress>>

    suspend fun markRead(lessonId: String)

    suspend fun markSolved(lessonId: String, exerciseId: String)
}
