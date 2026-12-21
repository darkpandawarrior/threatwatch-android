package io.github.darkpandawarrior.threatwatch.core.domain

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AlertLinkBusTest {
    private val a = AlertTarget("sub-a", "win-a")
    private val b = AlertTarget("sub-b", "win-b")

    @Test
    fun `a target published before any collector exists is delivered to the first one`() =
        runTest {
            val bus = AlertLinkBus()
            bus.publish(a)
            bus.target.test { assertEquals(a, awaitItem()) }
        }

    @Test
    fun `consume clears it, and a later collector sees nothing`() =
        runTest {
            val bus = AlertLinkBus()
            bus.publish(a)
            bus.consume(a)
            assertNull(bus.target.value)
            bus.target.test { assertNull(awaitItem()) }
        }

    @Test
    fun `consuming an old target does not drop a newer tap`() =
        runTest {
            val bus = AlertLinkBus()
            bus.publish(a)
            bus.publish(b)
            bus.consume(a)
            assertEquals(b, bus.target.value)
            bus.consume(b)
            assertNull(bus.target.value)
        }
}
