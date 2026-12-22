package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import java.util.concurrent.atomic.AtomicInteger

/** How a [RoughShape]'s points are joined. */
enum class ShapeKind { Polyline, Polygon, Curve }

/**
 * A static outline in a local coordinate box (interleaved `x,y`). Define it once as a top-level `val`;
 * the pen caches one generated path per shape per boil variant and draws it translated and scaled.
 */
class RoughShape(
    val points: FloatArray,
    val kind: ShapeKind = ShapeKind.Polygon,
) {
    internal val id: Int = counter.incrementAndGet()

    private companion object {
        val counter = AtomicInteger(0)
    }
}

/** Outlines for the props, each in a box roughly 100 units tall centred on (0,0); `Props.kt` draws them. */
internal object Shapes {
    val Shield =
        RoughShape(floatArrayOf(-40f, -50f, 0f, -60f, 40f, -50f, 42f, 0f, 30f, 30f, 0f, 56f, -30f, 30f, -42f, 0f))
    val Tick = RoughShape(floatArrayOf(-22f, 0f, -6f, 18f, 24f, -20f), ShapeKind.Polyline)
    val Crack = RoughShape(floatArrayOf(4f, -52f, -6f, -30f, 8f, -14f, -4f, 4f, 10f, 22f, 0f, 40f), ShapeKind.Polyline)
    val Shackle =
        RoughShape(floatArrayOf(-18f, 0f, -18f, -22f, -10f, -36f, 0f, -40f, 10f, -36f, 18f, -22f, 18f, 0f), ShapeKind.Curve)
    val Bell =
        RoughShape(floatArrayOf(-6f, -38f, -16f, -22f, -22f, 6f, -30f, 24f, -36f, 34f, 36f, 34f, 30f, 24f, 22f, 6f, 16f, -22f, 6f, -38f))
    val Cloud =
        RoughShape(
            floatArrayOf(
                -34f, 14f, -42f, 6f, -38f, -4f, -28f, -6f, -26f, -18f, -14f, -26f, -2f, -24f, 6f, -30f,
                18f, -26f, 24f, -16f, 36f, -14f, 42f, -4f, 40f, 8f, 34f, 14f,
            ),
        )
    val Canopy =
        RoughShape(
            floatArrayOf(
                -50f, 0f, -44f, -20f, -30f, -34f, -10f, -42f, 10f, -42f, 30f, -34f, 44f, -20f, 50f, 0f,
                33f, -6f, 17f, 0f, 0f, -6f, -17f, 0f, -33f, -6f,
            ),
        )
    val UmbrellaHook = RoughShape(floatArrayOf(0f, 40f, 0f, 50f, -6f, 55f, -12f, 50f), ShapeKind.Curve)
    val BinBody = RoughShape(floatArrayOf(-26f, -20f, 26f, -20f, 20f, 40f, -20f, 40f))
    val FlagA = RoughShape(floatArrayOf(0f, -46f, 18f, -50f, 36f, -44f, 34f, -34f, 36f, -26f, 18f, -30f, 0f, -26f))
    val FlagB = RoughShape(floatArrayOf(0f, -46f, 18f, -42f, 36f, -48f, 34f, -36f, 36f, -30f, 18f, -34f, 0f, -26f))
    // Nothing draws the next three, FlagA, FlagB or the tower legs now. They stay because ids are handed out in order
    // and seed the jitter, so removing one redraws every shape declared after it.
    val EnvelopeFlap = RoughShape(floatArrayOf(0f, 0f, 14f, 11f, 28f, 0f), ShapeKind.Polyline)
    val LaptopBase = RoughShape(floatArrayOf(-34f, 0f, 34f, 0f, 42f, 9f, -42f, 9f))
    val LaptopScreen = RoughShape(floatArrayOf(-30f, -40f, 30f, -40f, 30f, -2f, -30f, -2f))
    val CableLeft = RoughShape(floatArrayOf(-60f, 0f, -42f, 10f, -24f, 6f, -8f, 0f), ShapeKind.Curve)
    val CableRight = RoughShape(floatArrayOf(10f, 2f, 26f, 8f, 44f, 12f, 60f, 0f), ShapeKind.Curve)
    val BroomHead = RoughShape(floatArrayOf(-8f, 0f, 8f, 0f, 16f, 24f, -16f, 24f))
    val PlaneBody = RoughShape(floatArrayOf(-28f, -8f, 30f, 0f, -28f, 10f, -16f, 1f))
    val PlaneFold = RoughShape(floatArrayOf(-16f, 1f, 30f, 0f), ShapeKind.Polyline)
    val ZGlyph = RoughShape(floatArrayOf(-5f, -6f, 5f, -6f, -5f, 6f, 5f, 6f), ShapeKind.Polyline)
    val TowerLegL = RoughShape(floatArrayOf(-22f, 0f, -12f, -80f), ShapeKind.Polyline)
    val TowerLegR = RoughShape(floatArrayOf(22f, 0f, 12f, -80f), ShapeKind.Polyline)
    val DishBowl = RoughShape(floatArrayOf(-28f, -14f, -20f, 6f, 0f, 16f, 20f, 6f, 28f, -14f), ShapeKind.Curve)
    val Question = RoughShape(floatArrayOf(-6f, -10f, -6f, -16f, 0f, -20f, 6f, -16f, 5f, -8f, 0f, -4f, 0f, 2f), ShapeKind.Curve)
    val Note = RoughShape(floatArrayOf(-12f, -12f, 12f, -12f, 12f, 12f, -12f, 12f))

    /** A hand-ruled underline, 300 wide, sagging a hair in the middle. */
    val Underline = RoughShape(floatArrayOf(0f, 0f, 60f, -1f, 150f, 1.2f, 240f, -0.8f, 300f, 0.4f), ShapeKind.Polyline)
}
