package io.github.darkpandawarrior.threatwatch.core.security

import kotlin.test.Test
import kotlin.test.assertEquals

class CrashReportKeysTest {
    @Test
    fun `only allow-listed keys survive`() {
        val kept =
            CrashReportKeys.filter(
                mapOf("screen" to "feed", "email" to "a@b.c", "token" to "x", "last_http_status" to 503, "story_title" to "t"),
            )
        assertEquals(mapOf("screen" to "feed", "last_http_status" to 503), kept)
    }
}
