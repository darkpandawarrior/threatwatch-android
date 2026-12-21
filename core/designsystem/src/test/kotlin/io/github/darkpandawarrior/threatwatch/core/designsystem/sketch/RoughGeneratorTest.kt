package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoughGeneratorTest {
    private fun gen(
        seed: Int,
        roughness: Double = 1.0,
    ) = RoughGenerator(RoughOptions(seed = seed, roughness = roughness))

    @Test
    fun sameSeedGivesTheSameLine() {
        val a = gen(7).line(0f, 0f, 100f, 0f)
        val b = gen(7).line(0f, 0f, 100f, 0f)
        assertTrue(a.contentEquals(b))
    }

    @Test
    fun differentSeedGivesADifferentLine() {
        assertFalse(gen(7).line(0f, 0f, 100f, 0f).contentEquals(gen(8).line(0f, 0f, 100f, 0f)))
    }

    @Test
    fun sameSeedGivesTheSameEllipseCurveAndHachure() {
        assertTrue(gen(3).ellipse(0f, 0f, 40f, 30f).contentEquals(gen(3).ellipse(0f, 0f, 40f, 30f)))
        val pts = floatArrayOf(0f, 0f, 20f, 10f, 40f, 0f, 60f, 10f)
        assertTrue(gen(3).curve(pts).contentEquals(gen(3).curve(pts)))
        val sq = floatArrayOf(0f, 0f, 60f, 0f, 60f, 60f, 0f, 60f)
        assertTrue(gen(3).hachureFill(sq).contentEquals(gen(3).hachureFill(sq)))
    }

    @Test
    fun aLineIsDrawnTwiceLikeAPencil() {
        // Each pass is a move plus a cubic.
        assertEquals(4, gen(1).line(0f, 0f, 80f, 10f).opCount)
        val single = RoughGenerator(RoughOptions(seed = 1, disableMultiStroke = true))
        assertEquals(2, single.line(0f, 0f, 80f, 10f).opCount)
    }

    @Test
    fun zeroSeedIsStillDeterministic() {
        assertTrue(gen(0).line(0f, 0f, 50f, 50f).contentEquals(gen(0).line(0f, 0f, 50f, 50f)))
    }

    @Test
    fun roughnessMovesTheLineAwayFromTheStraightOne() {
        val calm = gen(5, roughness = 0.0).line(0f, 0f, 100f, 0f)
        val wild = gen(5, roughness = 3.0).line(0f, 0f, 100f, 0f)
        assertFalse(calm.contentEquals(wild))
        // A calm line stays on the axis: every y is exactly 0.
        for (i in 0 until calm.dataCount step 2) assertEquals(0f, calm.data[i + 1], 1e-4f)
    }

    @Test
    fun ellipseStaysNearItsBounds() {
        val e = gen(11).ellipse(0f, 0f, 60f, 40f)
        assertTrue(e.opCount > 4)
        assertTrue(e.maxAbs() < 40f, "ellipse strayed: ${e.maxAbs()}")
    }

    @Test
    fun hachureStaysInsideThePolygonAndFillsIt() {
        val h = gen(2).hachureFill(floatArrayOf(0f, 0f, 60f, 0f, 60f, 60f, 0f, 60f))
        assertTrue(h.opCount >= 8, "expected several hatch lines, got ${h.opCount} ops")
        assertTrue(h.maxAbs() < 75f, "hatching escaped the square: ${h.maxAbs()}")
    }

    @Test
    fun degenerateInputsProduceNothingInsteadOfCrashing() {
        assertTrue(gen(1).linearPath(floatArrayOf(5f, 5f)).isEmpty)
        assertTrue(gen(1).curve(floatArrayOf()).isEmpty)
        assertTrue(gen(1).hachureFill(floatArrayOf(0f, 0f, 10f, 0f)).isEmpty)
    }
}
