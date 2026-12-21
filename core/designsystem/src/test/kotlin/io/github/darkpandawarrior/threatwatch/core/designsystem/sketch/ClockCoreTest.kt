package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClockCoreTest {
    private val frame = 16_666_667L

    @Test
    fun aPausedClockAdvancesNothing() {
        val c = ClockCore()
        repeat(120) { assertFalse(c.advance(frame, playing = false)) }
        assertEquals(0L, c.timeNanos)
        assertEquals(0, c.boil)
    }

    @Test
    fun boilFlipsEightTimesASecondWhilePlaying() {
        val c = ClockCore()
        var flips = 0
        // One simulated second at 60 fps.
        repeat(60) { if (c.advance(frame, playing = true)) flips++ }
        assertEquals(BOIL_FPS, flips)
        assertTrue(c.timeMs in 999L..1001L)
    }

    @Test
    fun boilCyclesThroughTheVariantsAndWraps() {
        val c = ClockCore(boilFps = 8, variants = 4)
        val seen = HashSet<Int>()
        repeat(120) {
            c.advance(frame, playing = true)
            seen += c.boil
        }
        assertEquals(setOf(0, 1, 2, 3), seen)
    }

    @Test
    fun timeKeepsRunningWhenBoilIsOffButTheVariantIsFrozen() {
        val c = ClockCore()
        repeat(60) { c.advance(frame, playing = true, boilEnabled = false) }
        assertEquals(0, c.boil)
        assertTrue(c.timeMs > 900L)
    }

    @Test
    fun aLongFrameCannotSkipPastTheVariantCount() {
        val c = ClockCore(boilFps = 8, variants = 4)
        c.advance(5_000_000_000L, playing = true)
        assertTrue(c.boil in 0..3)
    }

    @Test
    fun resumingContinuesFromWhereItStopped() {
        val c = ClockCore()
        c.advance(500_000_000L, playing = true)
        val before = c.timeNanos
        c.advance(900_000_000L, playing = false)
        assertEquals(before, c.timeNanos)
        c.advance(100_000_000L, playing = true)
        assertEquals(before + 100_000_000L, c.timeNanos)
    }

    @Test
    fun blinkIsBriefAndPeriodic() {
        assertFalse(blinkClosed(0L))
        assertTrue(blinkClosed(3250L))
        assertTrue(blinkClosed(3250L + 3400L))
        assertFalse(blinkClosed(1700L))
    }
}
