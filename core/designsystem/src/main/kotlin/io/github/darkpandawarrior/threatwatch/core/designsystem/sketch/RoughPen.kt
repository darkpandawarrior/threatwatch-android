package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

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

/**
 * The pencil: colour, line weight, roughness, the current boil variant and the path cache. One pen per
 * scene. Shapes are generated in local space (a line is `(0,0)->(len,0)`) and positioned with canvas
 * transforms, so a moving limb or prop reuses its cached path and only a boil tick regenerates paths:
 * each shape has [BOIL_VARIANTS] variants, so after one full boil cycle nothing is generated at all.
 */
@Stable
class RoughPen(
    var color: Color = Color.Black,
) {
    var strokeWidth: Float = 1.6f
    var roughness: Float = 1f
    var bowing: Float = 1f
    var hachureGap: Float = 5f

    /** Boil variant 0 until [BOIL_VARIANTS]; set from the scene clock before drawing. */
    var variant: Int = 0
    var seedBase: Int = 0

    internal val cache = HashMap<Long, Path>(256)
    private val strokes = HashMap<Int, Stroke>()
    internal val drawOn = DrawOnPath()

    fun stroke(width: Float): Stroke {
        val k = (width * 8f).toInt()
        return strokes.getOrPut(k) { Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    }

    internal fun key(
        kind: Int,
        a: Int,
        b: Int,
    ): Long {
        val rq = (roughness * 8f).toInt().coerceIn(0, 63)
        val bq = (bowing * 8f).toInt().coerceIn(0, 31)
        return (kind.toLong() shl 47) or
            ((a and 0xFFFF).toLong() shl 31) or
            ((b and 0xFFFF).toLong() shl 15) or
            ((variant and 15).toLong() shl 11) or
            (rq.toLong() shl 5) or
            bq.toLong()
    }

    internal fun generator(key: Long): RoughGenerator {
        val seed = (((key xor seedBase.toLong()) * -7046029254386353131L) ushr 33).toInt() or 1
        return RoughGenerator(
            RoughOptions(
                roughness = roughness.toDouble(),
                bowing = bowing.toDouble(),
                strokeWidth = strokeWidth.toDouble(),
                hachureGap = hachureGap.toDouble(),
                seed = seed,
            ),
        )
    }

    internal inline fun cached(
        kind: Int,
        a: Int,
        b: Int,
        build: (RoughGenerator) -> RoughOps,
    ): Path {
        val k = key(kind, a, b)
        val hit = cache[k]
        if (hit != null) return hit
        if (cache.size >= MAX_CACHED_PATHS) cache.clear()
        val path = build(generator(k)).toPath()
        cache[k] = path
        return path
    }

    internal companion object {
        const val MAX_CACHED_PATHS = 900
        const val KIND_LINE = 1
        const val KIND_ELLIPSE = 2
        const val KIND_RECT = 3
        const val KIND_SHAPE = 8
        const val KIND_HACHURE = 4096
    }
}

internal fun RoughOps.toPath(): Path {
    val p = Path()
    var d = 0
    for (i in 0 until typeCount) {
        when (types[i]) {
            RoughOps.MOVE -> {
                p.moveTo(data[d], data[d + 1])
                d += 2
            }
            RoughOps.LINE -> {
                p.lineTo(data[d], data[d + 1])
                d += 2
            }
            else -> {
                p.cubicTo(data[d], data[d + 1], data[d + 2], data[d + 3], data[d + 4], data[d + 5])
                d += 6
            }
        }
    }
    return p
}

private const val RAD_TO_DEG = 57.29578f

/** A double-stroked, bowed pencil line from [from] to [to]. */
fun DrawScope.roughLine(
    pen: RoughPen,
    from: Offset,
    to: Offset,
    color: Color = pen.color,
    width: Float = pen.strokeWidth,
) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val len = sqrt(dx * dx + dy * dy)
    if (len < 0.5f) return
    val q = (len * 2f).roundToInt()
    val path = pen.cached(RoughPen.KIND_LINE, q, 0) { it.line(0f, 0f, q / 2f, 0f) }
    translate(from.x, from.y) {
        rotate(atan2(dy, dx) * RAD_TO_DEG, Offset.Zero) {
            drawPath(path, color, style = pen.stroke(width))
        }
    }
}

/** A hand-drawn ellipse (overshooting, overlapping loop) centred on [center]. */
fun DrawScope.roughEllipse(
    pen: RoughPen,
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color = pen.color,
    width: Float = pen.strokeWidth,
) {
    val a = (rx * 4f).roundToInt()
    val b = (ry * 4f).roundToInt()
    if (a < 1 || b < 1) return
    val path = pen.cached(RoughPen.KIND_ELLIPSE, a, b) { it.ellipse(0f, 0f, a / 2f, b / 2f) }
    translate(center.x, center.y) {
        drawPath(path, color, style = pen.stroke(width))
    }
}

fun DrawScope.roughCircle(
    pen: RoughPen,
    center: Offset,
    radius: Float,
    color: Color = pen.color,
    width: Float = pen.strokeWidth,
) = roughEllipse(pen, center, radius, radius, color, width)

/** A sketched rectangle: four double lines. */
fun DrawScope.roughRect(
    pen: RoughPen,
    topLeft: Offset,
    size: Size,
    color: Color = pen.color,
    width: Float = pen.strokeWidth,
) {
    val a = (size.width * 2f).roundToInt()
    val b = (size.height * 2f).roundToInt()
    if (a < 1 || b < 1) return
    val path = pen.cached(RoughPen.KIND_RECT, a, b) { it.rectangle(0f, 0f, a / 2f, b / 2f) }
    translate(topLeft.x, topLeft.y) {
        drawPath(path, color, style = pen.stroke(width))
    }
}

private fun generateShape(
    g: RoughGenerator,
    shape: RoughShape,
): RoughOps =
    when (shape.kind) {
        ShapeKind.Polyline -> g.linearPath(shape.points, close = false)
        ShapeKind.Polygon -> g.polygon(shape.points)
        ShapeKind.Curve -> g.curve(shape.points)
    }

/** Draws a cached [shape] at [at], uniformly scaled by [s] (stroke width is compensated so it stays [width]). */
fun DrawScope.roughPath(
    pen: RoughPen,
    shape: RoughShape,
    at: Offset = Offset.Zero,
    s: Float = 1f,
    color: Color = pen.color,
    width: Float = pen.strokeWidth,
) {
    val path = pen.cached(RoughPen.KIND_SHAPE + shape.id, 0, 0) { generateShape(it, shape) }
    drawLocal(path, at, s, color, pen.stroke(width / s))
}

fun DrawScope.roughPolygon(
    pen: RoughPen,
    shape: RoughShape,
    at: Offset = Offset.Zero,
    s: Float = 1f,
    color: Color = pen.color,
    width: Float = pen.strokeWidth,
) = roughPath(pen, shape, at, s, color, width)

/** [roughPath] revealed up to [fraction] (0..1) in pencil-stroke order. */
fun DrawScope.roughPathOn(
    pen: RoughPen,
    shape: RoughShape,
    fraction: Float,
    at: Offset = Offset.Zero,
    s: Float = 1f,
    color: Color = pen.color,
    width: Float = pen.strokeWidth,
) {
    if (fraction <= 0f) return
    val path = pen.cached(RoughPen.KIND_SHAPE + shape.id, 0, 0) { generateShape(it, shape) }
    drawLocal(pen.drawOn.trim(path, fraction), at, s, color, pen.stroke(width / s))
}

/** Pencil hatching inside the closed outline of [shape]; use a light [color] or low alpha. */
fun DrawScope.hachureFill(
    pen: RoughPen,
    shape: RoughShape,
    at: Offset = Offset.Zero,
    s: Float = 1f,
    color: Color = pen.color,
    width: Float = pen.strokeWidth * 0.55f,
) {
    val path = pen.cached(RoughPen.KIND_HACHURE + shape.id, 0, 0) { it.hachureFill(shape.points) }
    drawLocal(path, at, s, color, pen.stroke(width / s))
}

private fun DrawScope.drawLocal(
    path: Path,
    at: Offset,
    s: Float,
    color: Color,
    stroke: Stroke,
) {
    translate(at.x, at.y) {
        if (s == 1f) {
            drawPath(path, color, style = stroke)
        } else {
            scale(s, Offset.Zero) { drawPath(path, color, style = stroke) }
        }
    }
}
