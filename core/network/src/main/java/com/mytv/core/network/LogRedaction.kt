package com.mytv.core.network

import java.net.URI

object LogRedaction {
    private val sensitiveQueryKeys = setOf(
        "api_key", "token", "sign", "key", "auth", "password", "access_token", "authorization",
    )

    fun redactUrl(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val uri = URI(raw)
            val host = uri.host ?: return "***"
            val port = if (uri.port != -1) ":${uri.port}" else ""
            val path = uri.rawPath.orEmpty()
            val query = uri.rawQuery
                ?.split('&')
                ?.filter { it.isNotEmpty() }
                ?.joinToString("&") { part ->
                    val name = part.substringBefore('=').lowercase()
                    if (name in sensitiveQueryKeys) "${part.substringBefore('=')}=***" else part
                }
            buildString {
                append(uri.scheme ?: "http")
                append("://")
                append(host)
                append(port)
                append(path)
                if (!query.isNullOrEmpty()) {
                    append('?')
                    append(query)
                }
            }
        } catch (_: Exception) {
            "***"
        }
    }

    fun redactPath(path: String): String {
        if (path.isBlank()) return ""
        val name = path.substringAfterLast('/').substringAfterLast('\\')
        val ext = name.substringAfterLast('.', missingDelimiterValue = "")
            .takeIf { it.length in 1..8 && it.all(Char::isLetterOrDigit) }
        val hash = path.hashCode().toUInt().toString(16).padStart(8, '0')
        return if (ext != null) "file#$hash.$ext" else "file#$hash"
    }
}
