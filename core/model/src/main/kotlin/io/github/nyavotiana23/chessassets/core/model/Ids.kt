package io.github.nyavotiana23.chessassets.core.model

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class PlayerId(val value: String)

@Serializable
@JvmInline
value class TournamentId(val value: String)

@Serializable
@JvmInline
value class GameId(val value: String)
