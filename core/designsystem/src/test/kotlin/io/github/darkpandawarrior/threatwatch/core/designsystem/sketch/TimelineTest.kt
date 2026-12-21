package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TimelineTest {
    private val a = pose(lean = 0f)
    private val b = pose(lean = 40f)

    @Test
    fun keysMustBeOrderedByTime() {
        assertFailsWith<IllegalArgumentException> {
            PoseTrack(listOf(PoseKey(500, a), PoseKey(100, b)), 1000)
        }
        assertFailsWith<IllegalArgumentException> { FloatTrack(listOf(FloatKey(9, 1f), FloatKey(3, 2f)), 100) }
    }

    @Test
    fun aKeyAfterTheLoopEndIsRejected() {
        assertFailsWith<IllegalArgumentException> { PoseTrack(listOf(PoseKey(0, a), PoseKey(2000, b)), 1000) }
    }

    @Test
    fun samplingAtAKeyTimeGivesThatKeyAndTheMidpointBlendsLinearly() {
        val track = poseTrack(1000) {
            at(0, a)
            at(500, b, Ease.Linear)
            at(1000, a, Ease.Linear)
        }
        assertEquals(0f, track.poseAt(0).lean, 1e-4f)
        assertEquals(40f, track.poseAt(500).lean, 1e-4f)
        assertEquals(20f, track.poseAt(250).lean, 1e-4f)
        assertEquals(20f, track.poseAt(750).lean, 1e-4f)
    }

    @Test
    fun theTrackLoops() {
        val track = poseTrack(1000) {
            at(0, a)
            at(500, b, Ease.Linear)
            at(1000, a, Ease.Linear)
        }
        assertEquals(track.poseAt(250).lean, track.poseAt(3250).lean, 1e-4f)
    }

    @Test
    fun holdSnapsAtTheKeyInsteadOfBlending() {
        val track = poseTrack(1000) {
            at(0, a)
            at(600, b, Ease.Hold)
            at(1000, b)
        }
        assertEquals(0f, track.poseAt(599).lean, 1e-4f)
        assertEquals(40f, track.poseAt(600).lean, 1e-4f)
    }

    @Test
    fun reducedMotionReturnsTheKeyPoseNoMatterTheClock() {
        val track = poseTrack(1000) {
            at(0, a)
            at(500, b, Ease.Linear)
            at(1000, a, Ease.Linear)
        }
        assertEquals(track.poseAt(500), track.keyPose(500, reduced = true, timeMs = 123))
        assertEquals(track.poseAt(123), track.keyPose(500, reduced = false, timeMs = 123))
    }

    @Test
    fun aClipEmitsOrderedKeysThatEndExactlyAtTheEndTime() {
        val track = poseTrack(5000) { clip(100, 2000, Poses.Walk) }
        val times = track.keys.map { it.atMs }
        assertEquals(times.sorted(), times)
        assertEquals(100L, times.first())
        assertEquals(2100L, times.last())
        assertTrue(times.size > 4)
    }

    @Test
    fun floatTracksInterpolateAndLoop() {
        val t = floatTrack(1000) {
            at(0, 10f)
            at(1000, 30f, Ease.Linear)
        }
        assertEquals(20f, t.sample(500), 1e-4f)
        assertEquals(t.sample(250), t.sample(1250), 1e-4f)
    }

    @Test
    fun drawOnProgressIsClampedAndMonotonic() {
        assertEquals(0f, drawOnFraction(0, 100, 500), 0f)
        assertEquals(0f, drawOnFraction(100, 100, 500), 0f)
        assertEquals(1f, drawOnFraction(600, 100, 500), 0f)
        assertEquals(1f, drawOnFraction(9999, 100, 500), 0f)
        var last = 0f
        for (t in 100L..600L step 25L) {
            val f = drawOnFraction(t, 100, 500)
            assertTrue(f >= last)
            last = f
        }
    }
}
