package io.github.nyavotiana23.chessassets.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class Side {
    WHITE,
    BLACK,
    ;

    val opposite: Side get() = if (this == WHITE) BLACK else WHITE
}
