package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BeatsTest {
    @Test
    fun `one beat for each new check and none for the one already known`() {
        val beats = Beats()
        beats.see(10, 0)
        assertNull(beats.progress(0))
        beats.see(10, 100)
        assertNull(beats.progress(100), "the check from before the screen opened does not beat")

        beats.see(20, 1_000)
        assertEquals(0f, beats.progress(1_000))
        assertEquals(0.5f, beats.progress(1_600))
        assertNull(beats.progress(2_300))

        beats.see(20, 3_000)
        assertNull(beats.progress(3_000), "the same check again")
        beats.see(30, 3_000)
        assertEquals(0f, beats.progress(3_000))
    }

    @Test
    fun `the first check seen while waiting for one beats`() {
        val beats = Beats()
        beats.see(null, 0)
        beats.see(10, 500)
        assertEquals(0f, beats.progress(500))
    }
}
