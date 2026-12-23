package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.live.FeedHead
import io.github.darkpandawarrior.threatwatch.core.data.live.HeadCheck
import io.github.darkpandawarrior.threatwatch.core.data.live.LiveFeedCheck
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The one timer of the live feed, driven entirely by virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveFeedCheckTest {
    private val start = Instant.parse("2026-12-22T10:00:00Z")

    /** The test scheduler's time, as the clock. */
    private class VirtualClock(private val scope: TestScope, private val start: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId?): Clock = this

        var setBack: Duration = Duration.ZERO

        override fun instant(): Instant = start.plusMillis(scope.testScheduler.currentTime).minus(setBack)
    }

    private class FakeHead(private val clock: Clock) : FeedHead {
        override val answeredAt = MutableStateFlow<Instant?>(null)
        override val waiting = MutableStateFlow<Set<String>>(emptySet())
        var saved: Instant? = null

        /** Seconds after the start at which each check began. */
        val checkedAt = mutableListOf<Long>()
        var running = 0
        var mostAtOnce = 0
        var tookMs = 0L
        var answer: () -> HeadCheck = { HeadCheck.Answered(foundMore = false) }
        var shown = 0
        lateinit var startedAt: Instant

        var unreadable = false

        override suspend fun restore() {
            check(!unreadable) { "the saved copy cannot be read" }
            if (answeredAt.value == null) answeredAt.value = saved
        }

        override suspend fun check(): HeadCheck {
            checkedAt += Duration.between(startedAt, clock.instant()).seconds
            running++
            mostAtOnce = maxOf(mostAtOnce, running)
            try {
                delay(tookMs)
                return answer().also { if (it is HeadCheck.Answered) answeredAt.value = clock.instant() }
            } finally {
                running--
            }
        }

        override suspend fun show() {
            shown++
        }
    }

    private inner class Rig(test: TestScope) {
        val clock = VirtualClock(test, start)
        val head = FakeHead(clock).also { it.startedAt = start }
        val active = MutableStateFlow(true)
        val signedOut = MutableStateFlow(false)
        val check by lazy { LiveFeedCheck(head, clock, test.backgroundScope, active, signedOut) }
    }

    private fun TestScope.seconds(n: Long) {
        advanceTimeBy(n * 1_000)
        runCurrent()
    }

    @Test
    fun `asked to check, it checks at once and counts the minute from that answer`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.check
        seconds(10)
        rig.check.checkNow()
        runCurrent()
        assertEquals(listOf(10L), rig.head.checkedAt)
        seconds(60)
        assertEquals(listOf(10L, 70L), rig.head.checkedAt)
    }

    @Test
    fun `asked to check while it is backing off, it does not wait the backoff out`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = null) }
        rig.check
        seconds(60)
        seconds(5)
        rig.head.answer = { HeadCheck.Answered(foundMore = true) }
        rig.check.checkNow()
        runCurrent()
        assertEquals(listOf(60L, 65L), rig.head.checkedAt)
        assertEquals(1, rig.check.state.value.revision)
    }

    @Test
    fun `asked to check during the server's wait, it checks when that wait ends`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = Duration.ofSeconds(30)) }
        rig.check
        seconds(60)
        rig.head.answer = { HeadCheck.Answered(foundMore = false) }
        seconds(5)
        rig.check.checkNow()
        seconds(24)
        assertEquals(listOf(60L), rig.head.checkedAt, "the server's wait is obeyed")
        seconds(1)
        assertEquals(listOf(60L, 90L), rig.head.checkedAt)
    }

    @Test
    fun `a check asked for while one is running follows it, never beside it`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.tookMs = 2_000
        rig.check
        seconds(60)
        rig.check.checkNow()
        seconds(4)
        assertEquals(listOf(60L, 62L), rig.head.checkedAt)
        assertEquals(1, rig.head.mostAtOnce)
    }

    @Test
    fun `the state says when the reader has signed out, and when they are back`() = runTest {
        val rig = Rig(this)
        rig.check
        runCurrent()
        assertFalse(rig.check.state.value.signedOut)
        rig.signedOut.value = true
        runCurrent()
        assertTrue(rig.check.state.value.signedOut)
        rig.signedOut.value = false
        runCurrent()
        assertFalse(rig.check.state.value.signedOut)
    }

    @Test
    fun `it asks once a minute while active`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.check
        seconds(59)
        assertEquals(emptyList<Long>(), rig.head.checkedAt)
        seconds(1)
        seconds(60)
        seconds(60)
        assertEquals(listOf(60L, 120L, 180L), rig.head.checkedAt)
        assertEquals(start.plusSeconds(180), rig.check.state.value.lastSuccessAt)
    }

    @Test
    fun `it stops in the background and checks at once on return when the last success is old`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.check
        seconds(60)
        rig.active.value = false
        seconds(600)
        assertEquals(listOf(60L), rig.head.checkedAt)

        rig.active.value = true
        runCurrent()
        assertEquals(listOf(60L, 660L), rig.head.checkedAt)
    }

    @Test
    fun `a quick trip to the background does not ask early`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.check
        seconds(60)
        rig.active.value = false
        seconds(20)
        rig.active.value = true
        runCurrent()
        assertEquals(listOf(60L), rig.head.checkedAt)
        seconds(40)
        assertEquals(listOf(60L, 120L), rig.head.checkedAt)
    }

    @Test
    fun `a saved copy older than a minute is checked at once at start`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start.minusSeconds(3_600)
        rig.check
        runCurrent()
        assertEquals(listOf(0L), rig.head.checkedAt)
    }

    @Test
    fun `with nothing saved the screen's own first load gets a minute before the first check`() = runTest {
        val rig = Rig(this)
        rig.check
        runCurrent()
        assertEquals(emptyList<Long>(), rig.head.checkedAt)
        assertNull(rig.check.state.value.lastSuccessAt)
        seconds(60)
        assertEquals(listOf(60L), rig.head.checkedAt)
    }

    @Test
    fun `a clock set back does not hold the checks until it catches up`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.check
        seconds(30)
        rig.head.answeredAt.value = start.plusSeconds(7_200)
        seconds(90)
        assertEquals(listOf(60L, 120L), rig.head.checkedAt)
    }

    @Test
    fun `an answer from elsewhere puts the next check off`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.check
        seconds(50)
        rig.head.answeredAt.value = start.plusSeconds(50)
        seconds(59)
        assertEquals(emptyList<Long>(), rig.head.checkedAt)
        seconds(1)
        assertEquals(listOf(110L), rig.head.checkedAt)
    }

    @Test
    fun `failures back off up to ten minutes and one success restores the minute`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = null) }
        rig.check
        seconds(60 + 120 + 240 + 480 + 600 + 600)
        assertEquals(listOf(60L, 180L, 420L, 900L, 1_500L, 2_100L), rig.head.checkedAt)

        rig.head.answer = { HeadCheck.Answered(foundMore = false) }
        seconds(600)
        seconds(60)
        assertEquals(listOf(2_700L, 2_760L), rig.head.checkedAt.takeLast(2))
    }

    @Test
    fun `a Retry-After longer than the backoff is obeyed, also across a return to the app`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = Duration.ofSeconds(900)) }
        rig.check
        seconds(60)
        rig.active.value = false
        seconds(300)
        rig.active.value = true
        seconds(599)
        assertEquals(listOf(60L), rig.head.checkedAt)
        seconds(1)
        assertEquals(listOf(60L, 960L), rig.head.checkedAt)
    }

    @Test
    fun `a saved copy that cannot be read does not end the checks`() = runTest {
        val rig = Rig(this)
        rig.head.unreadable = true
        rig.check
        seconds(60)
        seconds(60)
        assertEquals(listOf(60L, 120L), rig.head.checkedAt)
    }

    @Test
    fun `a network that comes and goes does not reset the backoff`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = null) }
        rig.check
        seconds(60)
        rig.active.value = false
        seconds(5)
        rig.active.value = true
        runCurrent()
        assertEquals(listOf(60L), rig.head.checkedAt)
        seconds(115)
        assertEquals(listOf(60L, 180L), rig.head.checkedAt)
    }

    @Test
    fun `in a long outage a network that keeps returning asks no more than once a minute`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start.minusSeconds(3_600)
        rig.head.answer = { HeadCheck.Failed(retryAfter = null) }
        rig.check
        runCurrent()
        repeat(20) {
            seconds(5)
            rig.active.value = false
            seconds(1)
            rig.active.value = true
            runCurrent()
        }
        assertEquals(listOf(0L, 60L, 120L), rig.head.checkedAt)
    }

    @Test
    fun `coming back when the last answer is older than the wait asks at once`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = null) }
        rig.check
        seconds(60)
        rig.active.value = false
        seconds(100)
        rig.active.value = true
        runCurrent()
        assertEquals(listOf(60L, 160L), rig.head.checkedAt)
    }

    @Test
    fun `a clock set back during a failing spell does not hold the checks either`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = null) }
        rig.check
        seconds(60)
        rig.active.value = false
        runCurrent()
        rig.clock.setBack = Duration.ofHours(2)
        rig.active.value = true
        seconds(60)
        assertEquals(2, rig.head.checkedAt.size)
    }

    @Test
    fun `a clock set back during the server's wait does not hold the checks for hours`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = Duration.ofSeconds(30)) }
        rig.check
        seconds(60)
        rig.active.value = false
        runCurrent()
        rig.clock.setBack = Duration.ofHours(2)
        rig.head.answer = { HeadCheck.Answered(foundMore = false) }
        rig.active.value = true
        seconds(60)
        assertEquals(2, rig.head.checkedAt.size)
    }

    @Test
    fun `a check asked for during the server's wait still runs when the clock was set back meanwhile`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = { HeadCheck.Failed(retryAfter = Duration.ofSeconds(30)) }
        rig.check
        seconds(60)
        rig.check.checkNow()
        runCurrent()
        rig.active.value = false
        runCurrent()
        rig.clock.setBack = Duration.ofHours(2)
        rig.head.answer = { HeadCheck.Answered(foundMore = false) }
        rig.active.value = true
        runCurrent()
        assertEquals(2, rig.head.checkedAt.size)
    }

    @Test
    fun `two checks never run at once, however often the app comes and goes`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start.minusSeconds(3_600)
        rig.head.tookMs = 5_000
        rig.check
        runCurrent()
        assertTrue(rig.check.state.value.checking)
        repeat(5) {
            rig.active.value = false
            runCurrent()
            rig.active.value = true
            runCurrent()
        }
        assertEquals(1, rig.head.mostAtOnce)
        seconds(5)
        assertFalse(rig.check.state.value.checking)
    }

    @Test
    fun `the revision counts the checks that found more and the waiting keys come through`() = runTest {
        val rig = Rig(this)
        rig.head.saved = start
        rig.head.answer = {
            rig.head.waiting.value = setOf("a")
            HeadCheck.Answered(foundMore = true)
        }
        rig.check
        seconds(60)
        rig.head.answer = { HeadCheck.Answered(foundMore = false) }
        seconds(60)
        assertEquals(1, rig.check.state.value.revision)
        assertEquals(setOf("a"), rig.check.state.value.newKeys)
        rig.check.showNew()
        assertEquals(1, rig.head.shown)
    }
}
