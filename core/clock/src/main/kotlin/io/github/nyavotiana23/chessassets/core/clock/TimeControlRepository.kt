package io.github.nyavotiana23.chessassets.core.clock

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** A custom time control saved by the user (PRD F1.4). */
@Serializable
data class SavedTimeControl(val id: String, val control: TimeControl, val order: Int = 0)

/** Implemented in `:data`. */
interface TimeControlRepository {
    /** Sorted by [SavedTimeControl.order]. */
    fun observe(): Flow<List<SavedTimeControl>>

    /** Inserts or replaces by id. */
    suspend fun save(control: SavedTimeControl)

    suspend fun delete(id: String)

    /** Sets the order to that of [ids]. */
    suspend fun reorder(ids: List<String>)
}
