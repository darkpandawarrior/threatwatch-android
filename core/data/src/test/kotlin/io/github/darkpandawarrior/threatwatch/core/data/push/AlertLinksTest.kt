package io.github.darkpandawarrior.threatwatch.core.data.push

import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AlertLinksTest {
    private val sub = "8127922c-a1f5-47c1-ac3e-9886058a9dce"
    private val win = "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"

    @Test
    fun `a well-formed link yields its target`() {
        assertEquals(AlertTarget(sub, win), AlertLinks.fromUri("threatwatch://alerts/$sub/$win"))
        assertEquals(AlertTarget(sub, win), AlertLinks.fromUri("threatwatch://alerts/$sub/$win/?utm=x#frag"))
        assertEquals(AlertTarget(sub, win), AlertLinks.fromUri("THREATWATCH://ALERTS/${sub.uppercase()}/${win.uppercase()}"))
    }

    @Test
    fun `wrong scheme, host, arity or ids open nothing`() {
        assertNull(AlertLinks.fromUri(null))
        assertNull(AlertLinks.fromUri("https://alerts/$sub/$win"))
        assertNull(AlertLinks.fromUri("threatwatch://stories/$sub/$win"))
        assertNull(AlertLinks.fromUri("threatwatch://alerts/$sub"))
        assertNull(AlertLinks.fromUri("threatwatch://alerts/$sub/$win/extra"))
        assertNull(AlertLinks.fromUri("threatwatch://alerts/$sub/not-a-uuid"))
        assertNull(AlertLinks.fromUri("threatwatch://alerts/%2e%2e/$win"))
    }

    @Test
    fun `extras are read through the same validator`() {
        val ok = mapOf("subscription_id" to sub, "window_id" to win)
        assertEquals(AlertTarget(sub, win), AlertLinks.fromExtras { ok[it] })
        assertNull(AlertLinks.fromExtras { null })
        assertNull(AlertLinks.fromExtras { if (it == "window_id") "'; DROP TABLE x;--" else sub })
    }
}
