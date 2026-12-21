package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SketchStageTest {
    @Test
    fun penWidthIsDensityPerScale() {
        // 1.7dp at density 2.75 drawn at scale 1: 4.675 design units.
        assertEquals(4.675f, penWidthUnits(1.7f, 1f, 2.75f, 1f), 1e-3f)
    }

    @Test
    fun aZeroOrTinyScaleNeverProducesAnInfiniteOrHugePen() {
        // The first measure of a stage inside an expanding parent can be 0: the old maths divided by it and drew black blocks.
        for (s in listOf(0f, 1e-6f, 0.05f, 0.19f)) {
            val w = penWidthUnits(1.7f, 1.1f, 3f, s)
            assertTrue(w.isFinite() && w <= 9f, "scale $s gave $w")
        }
    }

    @Test
    fun theFirstFrameOfAnActorIsFiniteAndInsideItsStage() {
        val actor = Actor()
        Poses.Walk.keys[0].v.copyInto(actor.anim.target)
        actor.anim.update(0L)
        Skeleton.solve(actor.anim.current, 100f, 130f, 78f, true, actor.joints)
        val j = actor.joints
        for (v in listOf(j.headX, j.headY, j.frontHandX, j.frontHandY, j.backHandX, j.backHandY, j.frontFootX, j.frontFootY)) {
            assertTrue(v.isFinite() && v in -20f..380f, "joint out of range: $v")
        }
        assertTrue(j.headY < 130f - 50f, "head sits above the ground line")
    }
}
