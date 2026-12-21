package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Kotlin port of the sketchy-line algorithms from rough.js (MIT, (c) 2019 Preet Shihn):
 *   src/renderer.ts, src/math.ts, src/fillers/hachure-filler.ts, src/fillers/scan-line-hachure.ts
 * and of the scan-line hachure from hachure-fill (MIT, (c) 2023 Preet Shihn).
 * Output is a flat op list in plain floats so the generator runs (and is tested) on the JVM with no
 * Android types. See THIRD_PARTY_NOTICES.md.
 */

/** Options with rough.js defaults. [seed] 0 is mapped to 1 so a shape is always deterministic. */
data class RoughOptions(
    val roughness: Double = 1.0,
    val bowing: Double = 1.0,
    val maxRandomnessOffset: Double = 2.0,
    val curveFitting: Double = 0.95,
    val curveTightness: Double = 0.0,
    val curveStepCount: Double = 9.0,
    val hachureAngle: Double = -41.0,
    val hachureGap: Double = -1.0,
    val strokeWidth: Double = 1.0,
    val seed: Int = 1,
    val disableMultiStroke: Boolean = false,
    val disableMultiStrokeFill: Boolean = false,
    val preserveVertices: Boolean = false,
)

/** rough.js `Random`: a Lehmer (Park-Miller style, multiplier 48271) generator, deterministic per seed. */
internal class RoughRandom(seed: Int) {
    private var state = if (seed == 0) 1 else seed

    fun next(): Double {
        state *= 48271
        return (state and Int.MAX_VALUE).toDouble() / 2147483648.0
    }
}

/** Flat path ops: MOVE (2 floats), LINE (2), CUBIC (6). */
class RoughOps {
    internal var types = ByteArray(16)
    internal var typeCount = 0
    internal var data = FloatArray(64)
    internal var dataCount = 0

    val opCount: Int get() = typeCount
    val isEmpty: Boolean get() = typeCount == 0

    internal fun move(x: Double, y: Double) {
        addType(MOVE)
        addData(x)
        addData(y)
    }

    internal fun line(x: Double, y: Double) {
        addType(LINE)
        addData(x)
        addData(y)
    }

    internal fun cubic(x1: Double, y1: Double, x2: Double, y2: Double, x: Double, y: Double) {
        addType(CUBIC)
        addData(x1)
        addData(y1)
        addData(x2)
        addData(y2)
        addData(x)
        addData(y)
    }

    internal fun addAll(other: RoughOps) {
        for (i in 0 until other.typeCount) addType(other.types[i])
        for (i in 0 until other.dataCount) addData(other.data[i].toDouble())
    }

    fun contentEquals(other: RoughOps): Boolean =
        typeCount == other.typeCount &&
            dataCount == other.dataCount &&
            (0 until typeCount).all { types[it] == other.types[it] } &&
            (0 until dataCount).all { data[it] == other.data[it] }

    /** Largest absolute coordinate, handy for bounds checks in tests. */
    fun maxAbs(): Float {
        var m = 0f
        for (i in 0 until dataCount) m = max(m, abs(data[i]))
        return m
    }

    private fun addType(t: Byte) {
        if (typeCount == types.size) types = types.copyOf(types.size * 2)
        types[typeCount++] = t
    }

    private fun addData(v: Double) = addData(v.toFloat())

    private fun addData(v: Float) {
        if (dataCount == data.size) data = data.copyOf(data.size * 2)
        data[dataCount++] = v
    }

    internal companion object {
        const val MOVE: Byte = 0
        const val LINE: Byte = 1
        const val CUBIC: Byte = 2
    }
}

internal class Pt(
    val x: Double,
    val y: Double,
)

/** Generates sketchy op lists. One instance per shape: it owns the seeded random stream. */
class RoughGenerator(
    private val o: RoughOptions,
) {
    private var rnd = RoughRandom(o.seed)

    private fun random(): Double = rnd.next()

    private fun offset(
        min: Double,
        max: Double,
        gain: Double = 1.0,
    ): Double = o.roughness * gain * (random() * (max - min) + min)

    private fun offsetOpt(
        x: Double,
        gain: Double = 1.0,
    ): Double = offset(-x, x, gain)

    // ---- public shapes (rough.js: line, linearPath, polygon, rectangle, curve, ellipse) ----

    /** A double-stroked jittered line. */
    fun line(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
    ): RoughOps = RoughOps().also { doubleLine(x1.toDouble(), y1.toDouble(), x2.toDouble(), y2.toDouble(), it, false) }

    /** Open (or [close]d) polyline through interleaved `x,y` [points], each segment a double line. */
    fun linearPath(
        points: FloatArray,
        close: Boolean = false,
    ): RoughOps {
        val pts = toPts(points)
        val out = RoughOps()
        val len = pts.size
        if (len > 2) {
            for (i in 0 until len - 1) doubleLine(pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y, out, false)
            if (close) doubleLine(pts[len - 1].x, pts[len - 1].y, pts[0].x, pts[0].y, out, false)
        } else if (len == 2) {
            doubleLine(pts[0].x, pts[0].y, pts[1].x, pts[1].y, out, false)
        }
        return out
    }

    fun polygon(points: FloatArray): RoughOps = linearPath(points, close = true)

    fun rectangle(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
    ): RoughOps = polygon(floatArrayOf(x, y, x + width, y, x + width, y + height, x, y + height))

    /** Smooth Catmull-Rom style curve through interleaved [points], drawn twice with different jitter. */
    fun curve(points: FloatArray): RoughOps {
        val pts = toPts(points)
        val out = RoughOps()
        if (pts.isEmpty()) return out
        val o1 = curveWithOffset(pts, 1.0 * (1 + o.roughness * 0.2))
        out.addAll(o1)
        if (!o.disableMultiStroke) {
            val saved = rnd
            rnd = RoughRandom(if (o.seed != 0) o.seed + 1 else 0)
            val o2 = curveWithOffset(pts, 1.5 * (1 + o.roughness * 0.22))
            rnd = saved
            out.addAll(o2)
        }
        return out
    }

    /** Ellipse centred on [cx],[cy] with full [width] and [height]; the stroke overshoots and overlaps like a real pencil circle. */
    fun ellipse(
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
    ): RoughOps {
        val w = width.toDouble()
        val h = height.toDouble()
        val psq = sqrt(PI * 2 * sqrt(((w / 2) * (w / 2) + (h / 2) * (h / 2)) / 2))
        val stepCount = ceil(max(o.curveStepCount, (o.curveStepCount / sqrt(200.0)) * psq))
        val increment = (PI * 2) / stepCount
        var rx = abs(w / 2)
        var ry = abs(h / 2)
        val curveFitRandomness = 1 - o.curveFitting
        rx += offsetOpt(rx * curveFitRandomness)
        ry += offsetOpt(ry * curveFitRandomness)

        val out = RoughOps()
        val overlap = increment * offset(0.1, offset(0.4, 1.0))
        val ap1 = computeEllipsePoints(increment, cx.toDouble(), cy.toDouble(), rx, ry, 1.0, overlap)
        out.addAll(curveOps(ap1))
        if (!o.disableMultiStroke && o.roughness != 0.0) {
            val ap2 = computeEllipsePoints(increment, cx.toDouble(), cy.toDouble(), rx, ry, 1.5, 0.0)
            out.addAll(curveOps(ap2))
        }
        return out
    }

    /** Hachure (parallel pencil hatching) inside the closed polygon of interleaved [points]. */
    fun hachureFill(points: FloatArray): RoughOps {
        val out = RoughOps()
        if (points.size < 6) return out
        val lines = polygonHachureLines(listOf(toPts(points)))
        for (l in lines) doubleLine(l[0], l[1], l[2], l[3], out, true)
        return out
    }

    // ---- ports of the private helpers ----

    private fun doubleLine(
        x1: Double,
        y1: Double,
        x2: Double,
        y2: Double,
        out: RoughOps,
        filling: Boolean,
    ) {
        val singleStroke = if (filling) o.disableMultiStrokeFill else o.disableMultiStroke
        lineOps(x1, y1, x2, y2, out, move = true, overlay = false)
        if (!singleStroke) lineOps(x1, y1, x2, y2, out, move = true, overlay = true)
    }

    private fun lineOps(
        x1: Double,
        y1: Double,
        x2: Double,
        y2: Double,
        out: RoughOps,
        move: Boolean,
        overlay: Boolean,
    ) {
        val lengthSq = (x1 - x2) * (x1 - x2) + (y1 - y2) * (y1 - y2)
        val length = sqrt(lengthSq)
        val roughnessGain =
            when {
                length < 200 -> 1.0
                length > 500 -> 0.4
                else -> (-0.0016668) * length + 1.233334
            }
        var off = o.maxRandomnessOffset
        if (off * off * 100 > lengthSq) off = length / 10
        val halfOffset = off / 2
        val divergePoint = 0.2 + random() * 0.2
        var midDispX = o.bowing * o.maxRandomnessOffset * (y2 - y1) / 200
        var midDispY = o.bowing * o.maxRandomnessOffset * (x1 - x2) / 200
        midDispX = offsetOpt(midDispX, roughnessGain)
        midDispY = offsetOpt(midDispY, roughnessGain)
        val keep = o.preserveVertices
        if (move) {
            if (overlay) {
                val a = if (keep) 0.0 else offsetOpt(halfOffset, roughnessGain)
                val b = if (keep) 0.0 else offsetOpt(halfOffset, roughnessGain)
                out.move(x1 + a, y1 + b)
            } else {
                val a = if (keep) 0.0 else offsetOpt(off, roughnessGain)
                val b = if (keep) 0.0 else offsetOpt(off, roughnessGain)
                out.move(x1 + a, y1 + b)
            }
        }
        val spread = if (overlay) halfOffset else off
        val c1x = midDispX + x1 + (x2 - x1) * divergePoint + offsetOpt(spread, roughnessGain)
        val c1y = midDispY + y1 + (y2 - y1) * divergePoint + offsetOpt(spread, roughnessGain)
        val c2x = midDispX + x1 + 2 * (x2 - x1) * divergePoint + offsetOpt(spread, roughnessGain)
        val c2y = midDispY + y1 + 2 * (y2 - y1) * divergePoint + offsetOpt(spread, roughnessGain)
        val ex = x2 + (if (keep) 0.0 else offsetOpt(spread, roughnessGain))
        val ey = y2 + (if (keep) 0.0 else offsetOpt(spread, roughnessGain))
        out.cubic(c1x, c1y, c2x, c2y, ex, ey)
    }

    private fun curveWithOffset(
        points: List<Pt>,
        offset: Double,
    ): RoughOps {
        val ps = ArrayList<Pt>(points.size + 2)
        ps += Pt(points[0].x + offsetOpt(offset), points[0].y + offsetOpt(offset))
        ps += Pt(points[0].x + offsetOpt(offset), points[0].y + offsetOpt(offset))
        for (i in 1 until points.size) {
            ps += Pt(points[i].x + offsetOpt(offset), points[i].y + offsetOpt(offset))
            if (i == points.size - 1) ps += Pt(points[i].x + offsetOpt(offset), points[i].y + offsetOpt(offset))
        }
        return curveOps(ps)
    }

    private fun curveOps(points: List<Pt>): RoughOps {
        val len = points.size
        val out = RoughOps()
        if (len > 3) {
            val s = 1 - o.curveTightness
            out.move(points[1].x, points[1].y)
            var i = 1
            while (i + 2 < len) {
                val p = points[i]
                out.cubic(
                    p.x + (s * points[i + 1].x - s * points[i - 1].x) / 6,
                    p.y + (s * points[i + 1].y - s * points[i - 1].y) / 6,
                    points[i + 1].x + (s * p.x - s * points[i + 2].x) / 6,
                    points[i + 1].y + (s * p.y - s * points[i + 2].y) / 6,
                    points[i + 1].x,
                    points[i + 1].y,
                )
                i++
            }
        } else if (len == 3) {
            out.move(points[1].x, points[1].y)
            out.cubic(points[1].x, points[1].y, points[2].x, points[2].y, points[2].x, points[2].y)
        } else if (len == 2) {
            lineOps(points[0].x, points[0].y, points[1].x, points[1].y, out, move = true, overlay = true)
        }
        return out
    }

    private fun computeEllipsePoints(
        incrementIn: Double,
        cx: Double,
        cy: Double,
        rx: Double,
        ry: Double,
        offset: Double,
        overlap: Double,
    ): List<Pt> {
        var increment = incrementIn
        val all = ArrayList<Pt>()
        if (o.roughness == 0.0) {
            increment /= 4
            all += Pt(cx + rx * cos(-increment), cy + ry * sin(-increment))
            var angle = 0.0
            while (angle <= PI * 2) {
                all += Pt(cx + rx * cos(angle), cy + ry * sin(angle))
                angle += increment
            }
            all += Pt(cx + rx * cos(0.0), cy + ry * sin(0.0))
            all += Pt(cx + rx * cos(increment), cy + ry * sin(increment))
        } else {
            val radOffset = offsetOpt(0.5) - (PI / 2)
            all += Pt(
                offsetOpt(offset) + cx + 0.9 * rx * cos(radOffset - increment),
                offsetOpt(offset) + cy + 0.9 * ry * sin(radOffset - increment),
            )
            val endAngle = PI * 2 + radOffset - 0.01
            var angle = radOffset
            while (angle < endAngle) {
                all += Pt(
                    offsetOpt(offset) + cx + rx * cos(angle),
                    offsetOpt(offset) + cy + ry * sin(angle),
                )
                angle += increment
            }
            all += Pt(
                offsetOpt(offset) + cx + rx * cos(radOffset + PI * 2 + overlap * 0.5),
                offsetOpt(offset) + cy + ry * sin(radOffset + PI * 2 + overlap * 0.5),
            )
            all += Pt(
                offsetOpt(offset) + cx + 0.98 * rx * cos(radOffset + overlap),
                offsetOpt(offset) + cy + 0.98 * ry * sin(radOffset + overlap),
            )
            all += Pt(
                offsetOpt(offset) + cx + 0.9 * rx * cos(radOffset + overlap * 0.5),
                offsetOpt(offset) + cy + 0.9 * ry * sin(radOffset + overlap * 0.5),
            )
        }
        return all
    }

    // rough.js scan-line-hachure.ts
    private fun polygonHachureLines(polygons: List<List<Pt>>): List<DoubleArray> {
        val angle = o.hachureAngle + 90
        var gap = o.hachureGap
        if (gap < 0) gap = o.strokeWidth * 4
        val gapInt = floor(max(gap, 0.1) + 0.5).toInt().coerceAtLeast(1)
        var skipOffset = 1
        if (o.roughness >= 1) {
            if (random() > 0.7) skipOffset = gapInt
        }
        return HachureFill.lines(polygons, gapInt, angle, skipOffset)
    }

    private fun toPts(points: FloatArray): List<Pt> = List(points.size / 2) { Pt(points[it * 2].toDouble(), points[it * 2 + 1].toDouble()) }
}

/** Port of hachure-fill `hachureLines` (scan-line fill with a rotated scan direction). */
internal object HachureFill {
    private class Edge(
        val ymin: Double,
        val ymax: Double,
        var x: Double,
        val islope: Double,
    )

    fun lines(
        polygons: List<List<Pt>>,
        gap: Int,
        angle: Double,
        stepOffset: Int,
    ): List<DoubleArray> {
        val rotated = if (angle != 0.0) polygons.map { rotate(it, angle) } else polygons
        val lines = straight(rotated, max(gap, 1), stepOffset)
        if (angle == 0.0) return lines
        return lines.map { l ->
            val a = rotatePoint(l[0], l[1], -angle)
            val b = rotatePoint(l[2], l[3], -angle)
            doubleArrayOf(a[0], a[1], b[0], b[1])
        }
    }

    private fun rotatePoint(
        x: Double,
        y: Double,
        degrees: Double,
    ): DoubleArray {
        val a = (PI / 180) * degrees
        return doubleArrayOf(x * cos(a) - y * sin(a), x * sin(a) + y * cos(a))
    }

    private fun rotate(
        poly: List<Pt>,
        degrees: Double,
    ): List<Pt> =
        poly.map {
            val r = rotatePoint(it.x, it.y, degrees)
            Pt(r[0], r[1])
        }

    private fun straight(
        polygons: List<List<Pt>>,
        gap: Int,
        stepOffset: Int,
    ): List<DoubleArray> {
        val vertexArray = ArrayList<List<Pt>>()
        for (polygon in polygons) {
            if (polygon.isEmpty()) continue
            val v = ArrayList(polygon)
            val first = v.first()
            val last = v.last()
            if (first.x != last.x || first.y != last.y) v += Pt(first.x, first.y)
            if (v.size > 2) vertexArray += v
        }
        val lines = ArrayList<DoubleArray>()
        val edges = ArrayList<Edge>()
        for (v in vertexArray) {
            for (i in 0 until v.size - 1) {
                val p1 = v[i]
                val p2 = v[i + 1]
                if (p1.y != p2.y) {
                    val ymin = min(p1.y, p2.y)
                    edges +=
                        Edge(
                            ymin = ymin,
                            ymax = max(p1.y, p2.y),
                            x = if (ymin == p1.y) p1.x else p2.x,
                            islope = (p2.x - p1.x) / (p2.y - p1.y),
                        )
                }
            }
        }
        edges.sortWith(compareBy<Edge>({ it.ymin }, { it.x }, { it.ymax }))
        if (edges.isEmpty()) return lines

        var active = ArrayList<Edge>()
        var next = 0
        var y = edges[0].ymin
        var iteration = 0
        while (active.isNotEmpty() || next < edges.size) {
            while (next < edges.size && edges[next].ymin <= y) active += edges[next++]
            active = ArrayList(active.filter { it.ymax > y })
            active.sortBy { it.x }
            if (stepOffset != 1 || iteration % gap == 0) {
                if (active.size > 1) {
                    var i = 0
                    while (i + 1 < active.size) {
                        lines += doubleArrayOf(floor(active[i].x + 0.5), y, floor(active[i + 1].x + 0.5), y)
                        i += 2
                    }
                }
            }
            y += stepOffset
            for (e in active) e.x += stepOffset * e.islope
            iteration++
        }
        return lines
    }
}
