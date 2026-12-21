package io.github.darkpandawarrior.threatwatch.core.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExternalLinksTest {
    @Test
    fun `https links with a host pass unchanged`() {
        listOf(
            "https://example.com/report?id=1#top",
            "HTTPS://Example.com/x",
            "https://sub.example.co.uk:8443/a%20b",
            "https://[2001:db8::1]/",
        ).forEach { assertEquals(it, ExternalLinks.sanitize(it), it) }
    }

    @Test
    fun `everything that is not plain https is refused`() {
        listOf(
            null,
            "",
            "javascript:alert(1)",
            "JaVaScRiPt:alert(1)",
            "data:text/html,<script>alert(1)</script>",
            "file:///data/data/io.github.darkpandawarrior.threatwatch/files/session",
            "content://com.example.provider/secret",
            "intent://scan/#Intent;scheme=zxing;package=com.example;end",
            "android-app://com.example",
            "market://details?id=com.example",
            "http://example.com/",
            "ftp://example.com/",
            "//example.com/protocol-relative",
            "example.com/no-scheme",
            "https:example.com",
            "https:///no-host",
            "https://",
        ).forEach { assertNull(ExternalLinks.sanitize(it), it.toString()) }
    }

    @Test
    fun `credential tricks, hidden characters and oversized input are refused`() {
        listOf(
            "https://trusted.example@evil.example/",
            "https://user:pass@example.com/",
            "https://example.com/a b",
            " https://example.com/",
            "https://example.com/\n",
            "https://example.com/\u0000",
            "https://exam\tple.com/",
            "https://example.com\\@evil.example/",
            "https://example.com/" + "a".repeat(2100),
        ).forEach { assertNull(ExternalLinks.sanitize(it), it) }
    }
}
