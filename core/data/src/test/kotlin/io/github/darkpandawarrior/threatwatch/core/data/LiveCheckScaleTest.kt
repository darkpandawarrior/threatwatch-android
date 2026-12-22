package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.live.FeedHead
import io.github.darkpandawarrior.threatwatch.core.data.live.HeadCheck
import io.github.darkpandawarrior.threatwatch.core.data.live.LiveFeedCheck
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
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
import kotlin.random.Random
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * 24 hours of the live check on virtual time, ten times over: spells of a healthy network, a failing server,
 * a server that asks to be left alone, no network, the app in the background, and a network that drops and
 * returns every few seconds, all drawn from one seed. No two requests are closer than a minute, so a day
 * costs at most 1,441 of them, none is made off screen, and checks resume within ten minutes of the trouble
 * ending.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveCheckScaleTest {
    private enum class Spell { Healthy, Failing, AskedToWait, Offline, Background, Flapping, FlappingWhileFailing }

    private val start = Instant.parse("2026-12-22T00:00:00Z")

    private class Head(
        private val clock: Clock,
        private val random: Random,
    ) : FeedHead {
        override val answeredAt = MutableStateFlow<Instant?>(null)
        override val waiting = MutableStateFlow<Set<String>>(emptySet())
        var failing = false
        var askToWait = false
        val asked = mutableListOf<Instant>()

        override suspend fun restore() = Unit

        override suspend fun check(): HeadCheck {
            asked += clock.instant()
            delay(random.nextLong(50, 3_000))
            return when {
                askToWait -> HeadCheck.Failed(retryAfter = Duration.ofSeconds(random.nextLong(30, 300)))
                failing -> HeadCheck.Failed(retryAfter = null)
                else -> HeadCheck.Answered(foundMore = random.nextInt(5) == 0).also { answeredAt.value = clock.instant() }
            }
        }

        override suspend fun show() = Unit
    }

    private class Day(
        val requests: Int,
        val smallestGapSeconds: Long,
        val offScreen: Int,
        val worstRecoverySeconds: Long,
    )

    private fun day(seed: Long): Day {
        var result: Day? = null
        runTest {
            val random = Random(seed)
            val clock =
                object : Clock() {
                    override fun getZone(): ZoneId = ZoneOffset.UTC

                    override fun withZone(zone: ZoneId?): Clock = this

                    override fun instant(): Instant = start.plusMillis(testScheduler.currentTime)
                }
            val head = Head(clock, Random(seed + 1))
            val active = MutableStateFlow(true)
            LiveFeedCheck(head, clock, backgroundScope, active)
            var second = 0L
            var offScreen = 0
            var worstRecovery = 0L
            // Seconds the app has been on screen with a healthy server, unbroken; and whether it has answered since.
            var well = 0L
            var answeredSince = true
            while (second < DAY_SECONDS) {
                val spell = Spell.entries[random.nextInt(Spell.entries.size)]
                val length = random.nextLong(60, 3_600)
                head.failing = spell == Spell.Failing || spell == Spell.FlappingWhileFailing
                head.askToWait = spell == Spell.AskedToWait
                val flapping = spell == Spell.Flapping || spell == Spell.FlappingWhileFailing
                var flip = 0L
                repeat(length.coerceAtMost(DAY_SECONDS - second).toInt()) {
                    active.value =
                        when {
                            spell == Spell.Offline || spell == Spell.Background -> false
                            !flapping -> true
                            flip-- <= 0 -> {
                                flip = random.nextLong(1, 10)
                                !active.value
                            }
                            else -> active.value
                        }
                    val before = head.asked.size
                    runCurrent()
                    advanceTimeBy(1_000)
                    runCurrent()
                    second++
                    if (!active.value && head.asked.size > before) offScreen++
                    if (spell == Spell.Healthy) {
                        if (well == 0L) answeredSince = false
                        well++
                        if (!answeredSince && head.answeredAt.value?.isAfter(clock.instant().minusSeconds(well)) == true) {
                            answeredSince = true
                            worstRecovery = maxOf(worstRecovery, well)
                        }
                        assertTrue(answeredSince || well <= MAX_RECOVERY, "seed $seed, second $second: no check $well s after the trouble ended")
                    } else {
                        well = 0
                    }
                }
            }
            val gaps = head.asked.zipWithNext { a, b -> Duration.between(a, b).seconds }
            result = Day(head.asked.size, gaps.minOrNull() ?: 0, offScreen, worstRecovery)
        }
        return checkNotNull(result)
    }

    @Test
    fun `a day of trouble costs no more than one request a minute`() {
        val seed = scaleSeed("live-check", 5005)
        lateinit var days: List<Day>
        val took = measureTime { days = (0 until DAYS).map { day(seed + it * 2L) } }
        days.forEachIndexed { index, it ->
            val of = "seed $seed, day $index"
            assertTrue(it.smallestGapSeconds >= 60, "$of: two requests ${it.smallestGapSeconds} s apart")
            assertTrue(it.requests <= BOUND, "$of: ${it.requests} requests")
            assertTrue(it.offScreen == 0, "$of: ${it.offScreen} requests off screen")
        }
        scaleResult(
            "live-check",
            "days=$DAYS requestsPerDay=${days.minOf { it.requests }}..${days.maxOf { it.requests }} bound=$BOUND " +
                "smallestGap=${days.minOf { it.smallestGapSeconds }}s offScreen=0 worstRecovery=${days.maxOf { it.worstRecoverySeconds }}s wall=$took",
        )
    }

    private companion object {
        const val DAYS = 10
        const val DAY_SECONDS = 86_400L
        const val BOUND = 1_441
        const val MAX_RECOVERY = 600L
    }
}
