package io.github.nyavotiana23.chessassets.sync

import io.github.nyavotiana23.chessassets.core.model.TournamentId
import java.net.URLDecoder
import java.net.URLEncoder

/** `chessassets://join?v=1&e=<endpointName>&t=<token>&k=<tournamentId>`. */
data class QrPayload(val endpointName: String, val token: String, val tournamentId: TournamentId? = null) {
    fun format(): String = buildString {
        append(PREFIX).append("v=1&e=").append(encode(endpointName)).append("&t=").append(encode(token))
        tournamentId?.let { append("&k=").append(encode(it.value)) }
    }

    companion object {
        private const val PREFIX = "chessassets://join?"

        /** Returns null for anything that is not a version 1 join code. */
        fun parse(text: String): QrPayload? {
            if (!text.startsWith(PREFIX)) return null
            val params = runCatching {
                text.removePrefix(PREFIX).split('&').associate {
                    it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
                }
            }.getOrNull() ?: return null
            val endpoint = params["e"].orEmpty()
            val token = params["t"].orEmpty()
            if (params["v"] != "1" || endpoint.isEmpty() || token.isEmpty()) return null
            return QrPayload(endpoint, token, params["k"]?.takeIf { it.isNotEmpty() }?.let(::TournamentId))
        }

        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
