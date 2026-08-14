package com.mytv.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactionTest {
    @Test
    fun redactsSensitiveQueryParams() {
        val raw = "https://api.themoviedb.org/3/search/movie?api_key=secret&query=demo"
        assertEquals(
            "https://api.themoviedb.org/3/search/movie?api_key=***&query=demo",
            LogRedaction.redactUrl(raw),
        )
    }

    @Test
    fun redactsTokenInMatcherUrl() {
        val raw = "https://example.com/?token=example-token"
        assertEquals("https://example.com/?token=***", LogRedaction.redactUrl(raw))
    }

    @Test
    fun redactsPathToHashAndExtension() {
        val redacted = LogRedaction.redactPath("/115/电影/私人文件.mkv")
        assertTrue(redacted.startsWith("file#"))
        assertTrue(redacted.endsWith(".mkv"))
        assertFalse(redacted.contains("私人文件"))
    }
}
