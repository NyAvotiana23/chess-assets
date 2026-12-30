package io.github.nyavotiana23.chessassets.core.model

import java.io.InputStream
import java.io.OutputStream

enum class ImportMode { MERGE, REPLACE }

/** Backup and restore of all user data as one zip (PRD F11). Implemented in `:data`. */
interface BackupRepository {
    /** Writes the zip to [output]. The caller owns and closes the stream. */
    suspend fun export(output: OutputStream)

    /** Restores a zip written by [export]. All or nothing: on failure nothing changes and it throws. */
    suspend fun import(input: InputStream, mode: ImportMode)
}
