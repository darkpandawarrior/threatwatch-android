package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DialTouchTest {
    private val london = ZoneId.of("Europe/London")
    private val ring = DialRing(x = 100f, y = 100f, radius = 80f)

    private fun local(
        text: String,
        zone: ZoneId = london,
    ) = LocalDateTime.parse(text).atZone(zone).toInstant()

    @Test
    fun `a point gives its turn, clockwise from midnight at the top`() {
        assertEquals(0f, DialTouch.turnAt(ring, 100f, 20f), 0.001f)
        assertEquals(0.25f, DialTouch.turnAt(ring, 180f, 100f), 0.001f)
        assertEquals(0.5f, DialTouch.turnAt(ring, 100f, 180f), 0.001f)
        assertEquals(0.75f, DialTouch.turnAt(ring, 20f, 100f), 0.001f)
    }

    @Test
    fun `the ring runs from the inner circle to a finger's reach past the rim`() {
        assertTrue(DialTouch.onRing(ring, 100f, 20f, reach = 24f))
        assertTrue(DialTouch.onRing(ring, 100f, 100f - 103f, reach = 24f))
        assertTrue(DialTouch.onRing(ring, 100f, 100f - 45f, reach = 24f))
        assertFalse(DialTouch.onRing(ring, 100f, 100f - 40f, reach = 24f), "the clock in the middle")
        assertFalse(DialTouch.onRing(ring, 100f, 100f - 106f, reach = 24f), "past the rim")
    }

    @Test
    fun `a small dial still has a ring 48 wide`() {
        val small = DialRing(0f, 0f, radius = 40f)
        assertTrue(DialTouch.onRing(small, 0f, -16f, reach = 24f))
        assertTrue(DialTouch.onRing(small, 0f, -64f, reach = 24f))
    }

    @Test
    fun `only a movement round the ring turns the hand`() {
        // At the top of the ring, across is round and up or down is not.
        assertTrue(DialTouch.goesRound(ring, 100f, 20f, dx = 10f, dy = 2f))
        assertFalse(DialTouch.goesRound(ring, 100f, 20f, dx = 2f, dy = -10f))
        // At the side it is the other way about.
        assertTrue(DialTouch.goesRound(ring, 180f, 100f, dx = 1f, dy = 10f))
        assertFalse(DialTouch.goesRound(ring, 180f, 100f, dx = 10f, dy = 1f))
        // Up or down is round for 45 degrees each side of level: half the ring.
        assertTrue(DialTouch.goesRound(ring, 160f, 50f, dx = 0f, dy = 10f))
        assertFalse(DialTouch.goesRound(ring, 150f, 40f, dx = 0f, dy = 10f))
    }

    @Test
    fun `the short way round crosses midnight`() {
        assertEquals(0.1f, DialTouch.shortest(0.95f, 0.05f), 0.001f)
        assertEquals(-0.1f, DialTouch.shortest(0.05f, 0.95f), 0.001f)
        assertEquals(-0.5f, DialTouch.shortest(0f, 0.5f), 0.001f)
    }

    @Test
    fun `the nearest story is found across midnight`() {
        assertEquals(1, DialTouch.nearest(0.01f, listOf(0.2f, 0.98f)))
        assertNull(DialTouch.nearest(0.5f, emptyList()))
    }

    @Test
    fun `a hand passes what lies between, either way and across midnight`() {
        assertTrue(DialTouch.passed(0.95f, 0.05f, 0f))
        assertTrue(DialTouch.passed(0.05f, 0.95f, 0f))
        assertTrue(DialTouch.passed(0.1f, 0.2f, 0.2f), "stopping on it counts once")
        assertFalse(DialTouch.passed(0.2f, 0.3f, 0.2f), "leaving it does not count again")
        assertFalse(DialTouch.passed(0.1f, 0.2f, 0.5f))
        assertFalse(DialTouch.passed(0.1f, 0.1f, 0.1f))
    }

    @Test
    fun `on the days the clocks change a finger at 3 is on a story published at 3`() {
        // London springs forward on 28 March 2027 and goes back on 31 October 2027.
        val atThree = DialTouch.turnAt(ring, 142.43f, 57.57f)
        listOf("2027-03-28", "2027-10-31").forEach { day ->
            assertEquals(atThree, DialMath.dayFraction(local("${day}T03:00:00"), london), 0.001f, day)
        }
    }

    @Test
    fun `steps go by time and round from the hand at now`() {
        val keys = listOf("oldest", "middle", "newest")
        assertEquals("newest", DialTouch.step(keys, null, -1))
        assertEquals("oldest", DialTouch.step(keys, null, 1))
        assertEquals("middle", DialTouch.step(keys, "newest", -1))
        assertEquals("oldest", DialTouch.step(keys, "newest", 1))
        assertEquals("newest", DialTouch.step(keys, "gone", -1))
        assertNull(DialTouch.step(emptyList(), null, 1))
    }
}
