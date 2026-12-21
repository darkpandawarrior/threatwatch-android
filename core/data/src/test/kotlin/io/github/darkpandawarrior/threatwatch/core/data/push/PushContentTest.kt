package io.github.darkpandawarrior.threatwatch.core.data.push

import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PushContentTest {
    private val sub = "8127922c-a1f5-47c1-ac3e-9886058a9dce"
    private val win = "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"
    private val ids = mapOf("subscription_id" to sub, "window_id" to win)

    @Test
    fun `a data-only push reads title, body and ids from the data map`() {
        val c = PushContent.from(null, null, ids + mapOf("title" to "Ransomware", "body" to "3 new", "matched_count" to "3"))!!
        assertEquals(AlertTarget(sub, win), c.target)
        assertEquals("Ransomware", c.title)
        assertEquals("3 new", c.body)
        assertEquals(3, c.matchedCount)
    }

    @Test
    fun `the notification block wins over the data map`() {
        val c = PushContent.from("From block", "Block body", ids + mapOf("title" to "From data", "body" to "Data body"))!!
        assertEquals("From block", c.title)
        assertEquals("Block body", c.body)
    }

    @Test
    fun `matched_count is a string and anything that is not a number reads as zero`() {
        assertEquals(0, PushContent.from(null, null, ids + ("matched_count" to "many"))!!.matchedCount)
        assertEquals(0, PushContent.from(null, null, ids + ("matched_count" to "-4"))!!.matchedCount)
        assertEquals(0, PushContent.from(null, null, ids)!!.matchedCount)
        assertEquals(12, PushContent.from(null, null, ids + ("matched_count" to " 12 "))!!.matchedCount)
    }

    @Test
    fun `a push without both valid ids is ignored`() {
        assertNull(PushContent.from("t", "b", emptyMap()))
        assertNull(PushContent.from("t", "b", mapOf("window_id" to win)))
        assertNull(PushContent.from("t", "b", mapOf("subscription_id" to sub)))
        assertNull(PushContent.from("t", "b", mapOf("subscription_id" to "../../etc/passwd", "window_id" to win)))
        assertNull(PushContent.from("t", "b", mapOf("subscription_id" to sub, "window_id" to "1-1-1-1-1")))
    }

    @Test
    fun `ids are normalised to lower case and blank text becomes null`() {
        val c = PushContent.from("  ", "", mapOf("subscription_id" to sub.uppercase(), "window_id" to win.uppercase()))!!
        assertEquals(AlertTarget(sub, win), c.target)
        assertNull(c.title)
        assertNull(c.body)
    }

    @Test
    fun `oversized text is capped`() {
        val c = PushContent.from("t".repeat(5000), "b".repeat(50_000), ids)!!
        assertEquals(PushContent.MAX_TITLE, c.title!!.length)
        assertEquals(PushContent.MAX_BODY, c.body!!.length)
    }
}
