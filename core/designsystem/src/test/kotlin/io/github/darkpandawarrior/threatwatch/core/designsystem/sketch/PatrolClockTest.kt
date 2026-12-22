package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import kotlin.test.Test
import kotlin.test.assertEquals

class PatrolClockTest {
    private val react = 3000L

    @Test
    fun withoutAReactionThePatrolTimeIsTheSceneTime() {
        val clock = PatrolClock(seen = 0, reactMs = react)
        assertEquals(-1L, clock.step(500, 0, reduced = false))
        assertEquals(500L, clock.patrolMs(500))
    }

    @Test
    fun aNewKeyFreezesThePatrolAndTheWalkResumesFromWhereItStopped() {
        val clock = PatrolClock(seen = 0, reactMs = react)
        clock.step(1000, 0, reduced = false)
        assertEquals(0L, clock.step(1000, 1, reduced = false), "the reaction begins at once")
        assertEquals(1000L, clock.frozenAtMs, "frozen at the patrol time of the stop")
        assertEquals(1500L, clock.step(2500, 1, reduced = false))
        assertEquals(1000L, clock.patrolMs(2500), "the patrol stands still while reacting")
        assertEquals(-1L, clock.step(4000, 1, reduced = false), "the reaction is over after its length")
        assertEquals(1000L, clock.patrolMs(4000), "and the walk resumes from the frozen spot")
        assertEquals(2000L, clock.patrolMs(5000))
    }

    @Test
    fun aSecondKeyDuringAReactionRestartsItWithoutMovingThePatrolTime() {
        val clock = PatrolClock(seen = 0, reactMs = react)
        clock.step(1000, 1, reduced = false)
        assertEquals(0L, clock.step(2000, 2, reduced = false))
        assertEquals(-1L, clock.frozenAtMs, "not a fresh freeze")
        assertEquals(1000L, clock.patrolMs(2000))
        clock.step(5000, 2, reduced = false)
        assertEquals(1000L, clock.patrolMs(5000), "the frozen moment never advanced")
    }

    @Test
    fun reducedMotionNeverReacts() {
        val clock = PatrolClock(seen = 0, reactMs = react)
        assertEquals(-1L, clock.step(1000, 7, reduced = true))
        assertEquals(1000L, clock.patrolMs(1000))
    }

    @Test
    fun theFirstKeyAHeroIsBornWithIsNotNews() {
        val clock = PatrolClock(seen = 4, reactMs = react)
        assertEquals(-1L, clock.step(0, 4, reduced = false))
    }
}
