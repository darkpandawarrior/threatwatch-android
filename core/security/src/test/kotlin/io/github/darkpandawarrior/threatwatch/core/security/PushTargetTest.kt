package io.github.darkpandawarrior.threatwatch.core.security

import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PushTargetTest {
    private val w = "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
    private val s = "6BA7B810-9DAD-11D1-80B4-00C04FD430C8"

    private fun parse(window: String?, sub: String?) = PushTarget.parse(mapOf("window_id" to window, "subscription_id" to sub))

    @Test
    fun `two canonical uuids parse and are lower-cased`() {
        assertEquals(AlertTarget(subscriptionId = s.lowercase(), windowId = w), parse(w, s))
    }

    @Test
    fun `missing keys or a null map open nothing`() {
        assertNull(PushTarget.parse(null as Map<String, String?>?))
        assertNull(PushTarget.parse(emptyMap()))
        assertNull(parse(w, null))
        assertNull(parse(null, s))
        assertNull(PushTarget.parse(mapOf("window_id" to w)))
    }

    @Test
    fun `malicious or malformed ids are rejected`() {
        listOf(
            "",
            "w",
            "1-1-1-1-1", // UUID.fromString would accept this
            "../../etc/passwd",
            "../$w",
            "$w/../x",
            "$w ",
            " $w",
            "$w\n",
            "$w;DROP TABLE windows",
            "' OR '1'='1",
            "<script>alert(1)</script>",
            "javascript:alert(1)",
            "file:///etc/hosts",
            "3f2504e0-4f89-11d3-9a0c-0305e82c33012", // one char too long
            "3f2504e0-4f89-11d3-9a0c-0305e82c330", // one char short
            "3f2504e04f8911d39a0c0305e82c3301", // no dashes
            "zf2504e0-4f89-11d3-9a0c-0305e82c3301", // not hex
            "%33f2504e0-4f89-11d3-9a0c-0305e82c3301",
            "a".repeat(100_000),
        ).forEach { bad ->
            assertNull(parse(bad, s), "window_id=$bad")
            assertNull(parse(w, bad), "subscription_id=$bad")
        }
    }

    @Test
    fun `unrelated extras are ignored`() {
        val target = PushTarget.parse(mapOf("window_id" to w, "subscription_id" to s, "url" to "javascript:1", "matched_count" to "x"))
        assertEquals(AlertTarget(subscriptionId = s.lowercase(), windowId = w), target)
    }
}
