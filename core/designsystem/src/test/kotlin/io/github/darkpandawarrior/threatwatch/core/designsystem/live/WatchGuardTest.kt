package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchGuardTest {
    @Test
    fun `standing he is a little past the top`() {
        assertEquals(-60f, guardStation(123_456, standing = true))
    }

    /** Below the middle he would hang head down under the dial, which needs a band of empty screen there. */
    @Test
    fun `walking he paces the top of the dial there and back in a minute`() {
        assertEquals(-180f, guardStation(0, standing = false))
        assertEquals(-90f, guardStation(15_000, standing = false))
        assertEquals(0f, guardStation(30_000, standing = false))
        assertEquals(-90f, guardStation(45_000, standing = false))
        assertEquals(-180f, guardStation(60_000, standing = false))
        (0L..120_000L step 500L).forEach { assertTrue(guardStation(it, standing = false) in -180f..0f) }
    }

    @Test
    fun `he faces the way he walks`() {
        assertTrue(guardWalksRight(1_000))
        assertFalse(guardWalksRight(31_000))
        assertTrue(guardWalksRight(61_000))
    }

    @Test
    fun `the lantern is up for about a second after a story arrives`() {
        assertEquals(0f, lanternLift(0))
        assertEquals(1f, lanternLift(300))
        assertEquals(1f, lanternLift(800))
        assertTrue(lanternLift(100) in 0.3f..0.7f)
        assertEquals(0f, lanternLift(1_200))
        assertEquals(0f, lanternLift(9_000))
    }

    @Test
    fun `the arm points at the dot and is never left hanging`() {
        assertEquals(90f, lanternAim(10f, 0f), 0.1f)
        assertEquals(90f, lanternAim(-10f, 0f), 0.1f)
        assertEquals(135f, lanternAim(10f, -10f), 0.1f)
        assertEquals(70f, lanternAim(0f, 10f), 0.1f)
        assertEquals(160f, lanternAim(0f, -10f), 0.1f)
    }
}
