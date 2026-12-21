package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PoseTest {
    @Test
    fun lerpEndpointsAreTheInputPoses() {
        val a = Poses.Idle
        val b = Poses.Brace
        assertEquals(a, a.lerp(b, 0f))
        assertEquals(b, a.lerp(b, 1f))
        val mid = a.lerp(b, 0.5f)
        assertEquals((a.lean + b.lean) / 2f, mid.lean, 1e-4f)
    }

    @Test
    fun theAnimatorSnapsOnTheFirstFrame() {
        val anim = PoseAnimator()
        Poses.Wave.keys[0].v.copyInto(anim.target)
        anim.update(0L)
        assertEquals(Poses.Wave.keys[0], anim.current)
    }

    @Test
    fun theAnimatorSpringsOntoANewTarget() {
        val anim = PoseAnimator()
        Poses.Idle.v.copyInto(anim.target)
        anim.update(0L)
        Poses.Brace.v.copyInto(anim.target)
        var t = 0L
        var movedPartway = false
        while (t < 1500L) {
            t += 16L
            anim.update(t)
            if (t == 48L) movedPartway = anim.current.lean > Poses.Idle.lean && anim.current.lean != Poses.Brace.lean
        }
        assertTrue(movedPartway, "should be mid-flight after three frames")
        for (i in 0 until Pose.SIZE) {
            assertEquals(Poses.Brace.v[i], anim.current.v[i], 0.5f, "joint $i did not settle")
        }
    }

    @Test
    fun reducedMotionSnapsStraightToTheTarget() {
        val anim = PoseAnimator()
        Poses.Idle.v.copyInto(anim.target)
        anim.update(0L)
        Poses.Jump.v.copyInto(anim.target)
        anim.update(16L, snap = true)
        assertEquals(Poses.Jump, anim.current)
    }

    @Test
    fun aHugeTimeGapSnapsInsteadOfExploding() {
        val anim = PoseAnimator()
        Poses.Idle.v.copyInto(anim.target)
        anim.update(0L)
        Poses.Cheer.v.copyInto(anim.target)
        anim.update(60_000L)
        assertEquals(Poses.Cheer, anim.current)
    }

    @Test
    fun aStandingFigureRestsItsLowestFootOnTheGround() {
        val j = FigureJoints()
        Skeleton.solve(Poses.Idle, 100f, 200f, 100f, true, j)
        val lowest = maxOf(j.p[FigureJoints.F_FOOT + 1], j.p[FigureJoints.B_FOOT + 1])
        assertEquals(200f, lowest, 0.01f)
        assertTrue(j.headY < j.hipY, "head should be above the hip")
    }

    @Test
    fun sittingLowersTheHipAndFootStillTouchesTheGround() {
        val stand = FigureJoints()
        val sit = FigureJoints()
        Skeleton.solve(Poses.Idle, 0f, 200f, 100f, true, stand)
        Skeleton.solve(Poses.Sit, 0f, 200f, 100f, true, sit)
        assertTrue(sit.hipY > stand.hipY)
        assertEquals(200f, maxOf(sit.p[FigureJoints.F_FOOT + 1], sit.p[FigureJoints.B_FOOT + 1]), 0.01f)
    }

    @Test
    fun facingLeftMirrorsTheHands() {
        val right = FigureJoints()
        val left = FigureJoints()
        Skeleton.solve(Poses.Point, 100f, 200f, 100f, true, right)
        Skeleton.solve(Poses.Point, 100f, 200f, 100f, false, left)
        assertTrue(right.frontHandX > right.hipX)
        assertTrue(left.frontHandX < left.hipX)
        assertEquals(right.frontHandX - right.hipX, -(left.frontHandX - left.hipX), 0.01f)
    }

    @Test
    fun jumpingLiftsTheWholeBody() {
        val ground = FigureJoints()
        val air = FigureJoints()
        Skeleton.solve(Poses.Idle, 0f, 200f, 100f, true, ground)
        Skeleton.solve(pose(lift = 0.2f), 0f, 200f, 100f, true, air)
        assertTrue(abs((ground.hipY - air.hipY) - 20f) < 0.5f)
    }
}
