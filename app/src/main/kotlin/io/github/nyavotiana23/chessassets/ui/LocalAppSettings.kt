package io.github.nyavotiana23.chessassets.ui

import androidx.compose.runtime.compositionLocalOf
import io.github.nyavotiana23.chessassets.core.model.AppSettings

/** The current user settings, for composables that only render them (board appearance, animation speed). */
val LocalAppSettings = compositionLocalOf { AppSettings() }
