package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/*
 * Rough-drawn props. Every function draws at (cx, cy) with a nominal height of [size] canvas units, takes
 * its animation as plain numbers (a 0..1 progress, an angle, a phase in radians) and allocates nothing.
 * Shapes live in `Shapes` (RoughShape.kt); line work is drawn straight through the pen.
 */

private fun at(
    cx: Float,
    cy: Float,
    x: Float,
    y: Float,
    s: Float,
) = Offset(cx + x * s, cy + y * s)

private fun Color.fade(a: Float) = copy(alpha = alpha * a.coerceIn(0f, 1f))

/** A shield, hatched in [tint]; [tick] 0..1 draws a check mark on it, [crack] 0..1 a lightning crack. */
fun DrawScope.drawShield(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    tint: Color,
    tick: Float = 0f,
    crack: Float = 0f,
    color: Color = pen.color,
    tickColor: Color = tint,
    crackColor: Color = tint,
) {
    val s = size / 100f
    val p = Offset(cx, cy)
    hachureFill(pen, Shapes.Shield, p, s, tint.fade(0.55f))
    roughPath(pen, Shapes.Shield, p, s, color, pen.strokeWidth * 1.15f)
    if (tick > 0f) roughPathOn(pen, Shapes.Tick, tick, p, s, tickColor, pen.strokeWidth * 1.9f)
    if (crack > 0f) roughPathOn(pen, Shapes.Crack, crack, p, s, crackColor, pen.strokeWidth * 1.4f)
}

/** A padlock; [open] 0..1 lifts and swings the shackle clear. */
fun DrawScope.drawPadlock(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    open: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    rotate(-open * 38f, at(cx, cy, 18f, 0f, s)) {
        roughPath(pen, Shapes.Shackle, Offset(cx, cy - open * 10f * s), s, color)
    }
    val body = Offset(cx - 26f * s, cy)
    roughRect(pen, body, Size(52f * s, 44f * s), color, pen.strokeWidth * 1.1f)
    for (i in 1..4) {
        roughLine(pen, at(cx, cy, -22f, 8f * i, s), at(cx, cy, 22f, 8f * i - 6f, s), tint.fade(0.4f), pen.strokeWidth * 0.6f)
    }
    roughCircle(pen, at(cx, cy, 0f, 17f, s), 4f * s, color)
    roughLine(pen, at(cx, cy, 0f, 21f, s), at(cx, cy, 0f, 31f, s), color)
}

fun DrawScope.drawKey(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    angle: Float,
    color: Color = pen.color,
) {
    val s = size / 100f
    rotate(angle, Offset(cx, cy)) {
        roughCircle(pen, at(cx, cy, -32f, 0f, s), 10f * s, color)
        roughLine(pen, at(cx, cy, -22f, 0f, s), at(cx, cy, 32f, 0f, s), color)
        roughLine(pen, at(cx, cy, 20f, 0f, s), at(cx, cy, 20f, 11f, s), color)
        roughLine(pen, at(cx, cy, 30f, 0f, s), at(cx, cy, 30f, 13f, s), color)
    }
}

/** A magnifier whose lens is centred on (cx, cy), handle along [angle]; [glint] 0..1 flashes the highlight. */
fun DrawScope.drawMagnifier(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    angle: Float,
    glint: Float,
    color: Color = pen.color,
    glass: Color = color,
) {
    val r = size * 0.3f
    rotate(angle, Offset(cx, cy)) {
        roughCircle(pen, Offset(cx, cy), r, color, pen.strokeWidth * 1.2f)
        roughLine(pen, Offset(cx + r, cy), Offset(cx + r + size * 0.5f, cy), color, pen.strokeWidth * 2.2f)
        if (glint > 0f) {
            roughLine(pen, Offset(cx - r * 0.65f, cy - r * 0.15f), Offset(cx - r * 0.2f, cy - r * 0.62f), glass.fade(glint), pen.strokeWidth * 1.3f)
            roughLine(pen, Offset(cx - r * 0.45f, cy + r * 0.05f), Offset(cx - r * 0.2f, cy - r * 0.2f), glass.fade(glint), pen.strokeWidth)
        }
    }
}

/** A round radar screen with a sweeping beam trailing hatch lines; [blips] are `x,y` pairs in -1..1 of the radius. */
fun DrawScope.drawRadarScope(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    r: Float,
    sweepDeg: Float,
    beam: Color,
    blips: FloatArray? = null,
    color: Color = pen.color,
) {
    val c = Offset(cx, cy)
    roughCircle(pen, c, r, color, pen.strokeWidth * 1.1f)
    roughCircle(pen, c, r * 0.66f, color.fade(0.55f))
    roughCircle(pen, c, r * 0.33f, color.fade(0.4f))
    roughLine(pen, Offset(cx - r, cy), Offset(cx + r, cy), color.fade(0.35f), pen.strokeWidth * 0.6f)
    roughLine(pen, Offset(cx, cy - r), Offset(cx, cy + r), color.fade(0.35f), pen.strokeWidth * 0.6f)
    for (i in 0..4) {
        val a = (sweepDeg - i * 7f) * (PI / 180.0).toFloat()
        val end = Offset(cx + cos(a) * r * 0.97f, cy + sin(a) * r * 0.97f)
        roughLine(pen, c, end, beam.fade(1f - i * 0.2f), pen.strokeWidth * (if (i == 0) 1.5f else 0.9f))
    }
    if (blips != null) {
        var i = 0
        while (i + 1 < blips.size) {
            drawCircle(beam, pen.strokeWidth * 1.6f, Offset(cx + blips[i] * r, cy + blips[i + 1] * r))
            i += 2
        }
    }
}

/** Expanding ping rings around (cx, cy); [t] 0..1 loops. */
fun DrawScope.drawPing(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    maxR: Float,
    t: Float,
    color: Color,
) {
    for (i in 0..1) {
        val f = (t + i * 0.5f) % 1f
        roughCircle(pen, Offset(cx, cy), maxR * f, color.fade(1f - f), pen.strokeWidth * (1.4f - f))
    }
}

/** A radar dish on a mast. */
fun DrawScope.drawDish(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    angle: Float,
    color: Color = pen.color,
) {
    val s = size / 100f
    roughLine(pen, at(cx, cy, 0f, 18f, s), at(cx, cy, 0f, 50f, s), color)
    roughLine(pen, at(cx, cy, -16f, 50f, s), at(cx, cy, 16f, 50f, s), color)
    rotate(angle, at(cx, cy, 0f, 14f, s)) {
        roughPath(pen, Shapes.DishBowl, Offset(cx, cy), s, color, pen.strokeWidth * 1.1f)
        roughLine(pen, at(cx, cy, 0f, 8f, s), at(cx, cy, 6f, -28f, s), color)
        drawCircle(color, 3f * s, at(cx, cy, 6f, -30f, s))
    }
}

/** An alarm bell hung from a bracket, swinging by [swingDeg]; [ringing] 0..1 draws the sound marks. */
fun DrawScope.drawBell(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    swingDeg: Float,
    ringing: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    val pivot = at(cx, cy, 0f, -46f, s)
    roughLine(pen, at(cx, cy, -22f, -48f, s), at(cx, cy, 22f, -48f, s), color)
    rotate(swingDeg, pivot) {
        roughLine(pen, pivot, at(cx, cy, 0f, -38f, s), color)
        hachureFill(pen, Shapes.Bell, Offset(cx, cy), s, tint.fade(0.5f))
        roughPath(pen, Shapes.Bell, Offset(cx, cy), s, color, pen.strokeWidth * 1.15f)
        roughCircle(pen, at(cx, cy, swingDeg * -0.15f, 42f, s), 4.5f * s, color)
    }
    if (ringing > 0f) {
        for (side in intArrayOf(-1, 1)) {
            for (i in 0..1) {
                val d = (40f + i * 9f) * side
                roughLine(pen, at(cx, cy, d, -6f - i * 10f, s), at(cx, cy, d + 8f * side, -14f - i * 14f, s), tint.fade(ringing), pen.strokeWidth * 1.2f)
            }
        }
    }
}

/** A laptop seen from the side-front; [glow] 0..1 lights the screen, [typed] 0..1 fills it with lines. */
fun DrawScope.drawLaptop(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    glow: Float,
    typed: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    val p = Offset(cx, cy)
    hachureFill(pen, Shapes.LaptopScreen, p, s, tint.fade(0.45f * glow))
    roughPath(pen, Shapes.LaptopScreen, p, s, color)
    roughPath(pen, Shapes.LaptopBase, p, s, color)
    val lines = (typed * 4f)
    for (i in 0..3) {
        if (lines > i) {
            val len = (14f + 8f * ((i * 7) % 3)) * (if (lines > i + 1) 1f else lines - i)
            roughLine(pen, at(cx, cy, -22f, -32f + i * 8f, s), at(cx, cy, -22f + len, -32f + i * 8f, s), tint, pen.strokeWidth * 0.9f)
        }
    }
}

/** A cable cut in two with a gap and, when [spark] > 0, a flicker of sparks across it. */
fun DrawScope.drawCable(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    spark: Float,
    sparkColor: Color,
    color: Color = pen.color,
) {
    val s = size / 120f
    val p = Offset(cx, cy)
    roughPath(pen, Shapes.CableLeft, p, s, color, pen.strokeWidth * 1.5f)
    roughPath(pen, Shapes.CableRight, p, s, color, pen.strokeWidth * 1.5f)
    roughRect(pen, at(cx, cy, -66f, -5f, s), Size(8f * s, 10f * s), color)
    roughRect(pen, at(cx, cy, 58f, -5f, s), Size(8f * s, 10f * s), color)
    if (spark > 0f) {
        for (i in 0..5) {
            val a = (i * 60f + spark * 40f) * (PI / 180.0).toFloat()
            val len = (8f + 6f * ((i * 5) % 3)) * s
            val mid = at(cx, cy, 1f, 3f, s)
            roughLine(pen, Offset(mid.x + cos(a) * 3f * s, mid.y + sin(a) * 3f * s), Offset(mid.x + cos(a) * len, mid.y + sin(a) * len), sparkColor.fade(spark), pen.strokeWidth * 1.2f)
        }
    }
}

/** A little virus critter. [phase] (radians) scuttles its legs. */
fun DrawScope.drawBug(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    phase: Float,
    faceRight: Boolean,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    val f = if (faceRight) 1f else -1f
    val body = Offset(cx, cy)
    roughEllipse(pen, body, 26f * s, 18f * s, color, pen.strokeWidth * 1.1f)
    roughCircle(pen, at(cx, cy, 30f * f, -2f, s), 11f * s, color)
    drawCircle(tint, 2.4f * s, at(cx, cy, 33f * f, -5f, s))
    roughLine(pen, at(cx, cy, 36f * f, -11f, s), at(cx, cy, 46f * f, -26f, s), color)
    roughLine(pen, at(cx, cy, 31f * f, -12f, s), at(cx, cy, 36f * f, -28f, s), color)
    for (i in 0..2) {
        val sw = sin(phase + i * 2.1f) * 7f
        val bx = (-12f + i * 12f) * f
        roughLine(pen, at(cx, cy, bx, 14f, s), at(cx, cy, bx + sw - 6f * f, 30f, s), color)
        roughLine(pen, at(cx, cy, bx, -14f, s), at(cx, cy, bx - sw - 6f * f, -26f, s), color.fade(0.7f))
    }
    for (i in 0..2) drawCircle(tint.fade(0.7f), 2.6f * s, at(cx, cy, (-14f + i * 12f) * f, abs(i - 1) * 3f, s))
}

/** A brick wall of [cols] x [rows], with only the first [built] bricks drawn (a firewall going up). */
fun DrawScope.drawBricks(
    pen: RoughPen,
    left: Float,
    bottom: Float,
    brickW: Float,
    brickH: Float,
    cols: Int,
    rows: Int,
    built: Int,
    tint: Color,
    color: Color = pen.color,
) {
    var n = 0
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            if (n++ >= built) return
            val shift = if (r % 2 == 1) brickW * 0.5f else 0f
            val x = left + c * brickW - shift
            if (x < left - 0.01f) continue
            val tl = Offset(x, bottom - (r + 1) * brickH)
            roughRect(pen, tl, Size(brickW, brickH), color, pen.strokeWidth * 0.9f)
            if ((r + c) % 3 == 0) roughLine(pen, Offset(tl.x + 2f, tl.y + brickH * 0.35f), Offset(tl.x + brickW * 0.5f, tl.y + brickH * 0.35f), tint.fade(0.7f), pen.strokeWidth * 0.6f)
        }
    }
}

fun DrawScope.drawCloud(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 60f
    hachureFill(pen, Shapes.Cloud, Offset(cx, cy), s, tint.fade(0.4f))
    roughPath(pen, Shapes.Cloud, Offset(cx, cy), s, color)
}

/** An umbrella held at its handle's lower end (cx, cy is the canopy centre); [tilt] degrees about the canopy centre. */
fun DrawScope.drawUmbrella(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    tilt: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    rotate(tilt, Offset(cx, cy)) {
        hachureFill(pen, Shapes.Canopy, Offset(cx, cy), s, tint.fade(0.5f))
        roughPath(pen, Shapes.Canopy, Offset(cx, cy), s, color, pen.strokeWidth * 1.15f)
        roughLine(pen, at(cx, cy, 0f, -6f, s), at(cx, cy, 0f, 40f, s), color)
        roughPath(pen, Shapes.UmbrellaHook, Offset(cx, cy), s, color)
        roughLine(pen, at(cx, cy, 0f, -42f, s), at(cx, cy, 0f, -50f, s), color)
    }
}

fun DrawScope.drawBroom(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    angle: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    rotate(angle, Offset(cx, cy)) {
        roughLine(pen, at(cx, cy, 0f, -60f, s), Offset(cx, cy), color, pen.strokeWidth * 1.3f)
        roughPath(pen, Shapes.BroomHead, Offset(cx, cy), s, color)
        for (i in -2..2) roughLine(pen, at(cx, cy, i * 5f, 8f, s), at(cx, cy, i * 6.4f, 26f, s), tint.fade(0.8f), pen.strokeWidth * 0.7f)
    }
}

/** A bin centred on (cx, cy); [lidOpen] 0..1 tips the lid up and back. */
fun DrawScope.drawBin(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    lidOpen: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    roughPath(pen, Shapes.BinBody, Offset(cx, cy), s, color, pen.strokeWidth * 1.1f)
    for (i in -1..1) roughLine(pen, at(cx, cy, i * 10f, -10f, s), at(cx, cy, i * 8f, 32f, s), tint.fade(0.7f), pen.strokeWidth * 0.8f)
    rotate(-lidOpen * 62f, at(cx, cy, -28f, -22f, s)) {
        roughLine(pen, at(cx, cy, -30f, -22f, s), at(cx, cy, 30f, -22f, s), color, pen.strokeWidth * 1.2f)
        roughLine(pen, at(cx, cy, -6f, -22f, s), at(cx, cy, -6f, -29f, s), color)
        roughLine(pen, at(cx, cy, -6f, -29f, s), at(cx, cy, 6f, -29f, s), color)
        roughLine(pen, at(cx, cy, 6f, -29f, s), at(cx, cy, 6f, -22f, s), color)
    }
}

/** A flag on a pole planted at (cx, groundY); [flip] alternates the cloth shape for a wave. */
fun DrawScope.drawFlag(
    pen: RoughPen,
    cx: Float,
    groundY: Float,
    size: Float,
    flip: Boolean,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    val base = Offset(cx, groundY - 26f * s)
    roughLine(pen, Offset(cx, groundY), at(base.x, base.y, 0f, -46f, s), color, pen.strokeWidth * 1.3f)
    val cloth = if (flip) Shapes.FlagB else Shapes.FlagA
    hachureFill(pen, cloth, base, s, tint.fade(0.6f))
    roughPath(pen, cloth, base, s, color)
}

/** An envelope with its top-left at (x, y) before rotating [angle] degrees about its centre. */
fun DrawScope.drawEnvelope(
    pen: RoughPen,
    x: Float,
    y: Float,
    size: Float,
    angle: Float,
    color: Color = pen.color,
) {
    val s = size / 28f
    val centre = Offset(x + 14f * s, y + 10f * s)
    rotate(angle, centre) {
        roughRect(pen, Offset(x, y), Size(28f * s, 20f * s), color)
        roughPath(pen, Shapes.EnvelopeFlap, Offset(x, y), s, color, pen.strokeWidth * 0.9f)
    }
}

/** An envelope torn in two, the halves drifting apart by [apart] units. */
fun DrawScope.drawBrokenEnvelope(
    pen: RoughPen,
    x: Float,
    y: Float,
    size: Float,
    angle: Float,
    apart: Float,
    color: Color = pen.color,
) {
    val s = size / 28f
    rotate(angle, Offset(x + 14f * s, y + 10f * s)) {
        roughLine(pen, Offset(x - apart, y), Offset(x + 14f * s - apart, y + 3f * s), color)
        roughLine(pen, Offset(x - apart, y), Offset(x - apart, y + 20f * s), color)
        roughLine(pen, Offset(x - apart, y + 20f * s), Offset(x + 12f * s - apart, y + 18f * s), color)
        roughLine(pen, Offset(x + 16f * s + apart, y + 2f * s), Offset(x + 28f * s + apart, y), color)
        roughLine(pen, Offset(x + 28f * s + apart, y), Offset(x + 28f * s + apart, y + 20f * s), color)
        roughLine(pen, Offset(x + 28f * s + apart, y + 20f * s), Offset(x + 14f * s + apart, y + 18f * s), color)
    }
}

/** A stool with its seat top at [seatY], centred on cx. */
fun DrawScope.drawStool(
    pen: RoughPen,
    cx: Float,
    seatY: Float,
    width: Float,
    groundY: Float,
    color: Color = pen.color,
) {
    roughLine(pen, Offset(cx - width / 2f, seatY), Offset(cx + width / 2f, seatY), color, pen.strokeWidth * 1.4f)
    roughLine(pen, Offset(cx - width * 0.38f, seatY), Offset(cx - width * 0.46f, groundY), color)
    roughLine(pen, Offset(cx + width * 0.38f, seatY), Offset(cx + width * 0.46f, groundY), color)
}

/** Three rising z glyphs. [t] 0..1 loops. */
fun DrawScope.drawZzz(
    pen: RoughPen,
    x: Float,
    y: Float,
    size: Float,
    t: Float,
    color: Color,
) {
    for (i in 0..2) {
        val f = ((t + i / 3f) % 1f)
        val sc = size * (0.45f + 0.55f * f) / 12f
        roughPath(pen, Shapes.ZGlyph, Offset(x + f * size * 0.8f + i * 2f, y - f * size * 2.2f), sc, color.fade(1f - f * f), pen.strokeWidth)
    }
}

/** A butterfly net: hoop at (cx, cy) with mesh, handle trailing back along [angle]. */
fun DrawScope.drawNet(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    angle: Float,
    color: Color = pen.color,
) {
    val r = size * 0.28f
    rotate(angle, Offset(cx, cy)) {
        roughCircle(pen, Offset(cx, cy), r, color, pen.strokeWidth * 1.2f)
        for (i in -1..1) roughLine(pen, Offset(cx - r * 0.8f, cy + i * r * 0.5f), Offset(cx + r * 0.8f, cy + i * r * 0.5f), color.fade(0.4f), pen.strokeWidth * 0.5f)
        roughLine(pen, Offset(cx - r, cy), Offset(cx - r - size * 0.6f, cy), color, pen.strokeWidth * 1.8f)
    }
}

/** A security camera on a wall mount; [covered] 0..1 draws a hand-sized slash over the lens. */
fun DrawScope.drawCamera(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    covered: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    roughLine(pen, at(cx, cy, -30f, -28f, s), at(cx, cy, -30f, 30f, s), color, pen.strokeWidth * 1.4f)
    roughLine(pen, at(cx, cy, -30f, -10f, s), at(cx, cy, -14f, -10f, s), color)
    rotate(12f, at(cx, cy, -14f, -10f, s)) {
        roughRect(pen, at(cx, cy, -14f, -22f, s), Size(54f * s, 26f * s), color, pen.strokeWidth * 1.1f)
        roughCircle(pen, at(cx, cy, 40f, -9f, s), 10f * s, color)
        drawCircle(tint.fade(1f - covered * 0.8f), 3f * s, at(cx, cy, 40f, -9f, s))
    }
    if (covered > 0f) roughLine(pen, at(cx, cy, 24f, 4f, s), at(cx, cy, 56f, -26f, s), tint.fade(covered), pen.strokeWidth * 2f)
}

/** A cork board with sticky notes; [notes] 0..4 of them pinned. */
fun DrawScope.drawBoard(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    notes: Int,
    tint: Color,
    color: Color = pen.color,
) {
    roughRect(pen, Offset(cx - w / 2f, cy - h / 2f), Size(w, h), color, pen.strokeWidth * 1.2f)
    val noteS = h / 48f
    for (i in 0 until notes.coerceAtMost(4)) {
        val nx = cx - w * 0.33f + (i % 2) * w * 0.4f
        val ny = cy - h * 0.2f + (i / 2) * h * 0.4f
        val rot = (i * 7 - 9).toFloat()
        rotate(rot, Offset(nx, ny)) {
            hachureFill(pen, Shapes.Note, Offset(nx, ny), noteS, tint.fade(0.55f))
            roughPath(pen, Shapes.Note, Offset(nx, ny), noteS, color, pen.strokeWidth * 0.9f)
        }
        drawCircle(tint, pen.strokeWidth * 1.1f, Offset(nx, ny - 11f * noteS))
    }
}

/** A lattice watch tower with its platform at the top; returns the platform height above [groundY]. */
fun DrawScope.drawTower(
    pen: RoughPen,
    cx: Float,
    groundY: Float,
    height: Float,
    color: Color = pen.color,
): Float {
    val s = height / 80f
    val p = Offset(cx, groundY)
    roughPath(pen, Shapes.TowerLegL, p, s, color, pen.strokeWidth * 1.2f)
    roughPath(pen, Shapes.TowerLegR, p, s, color, pen.strokeWidth * 1.2f)
    for (i in 1..3) {
        val y = -i * 20f
        val half = 22f - i * 3.4f
        roughLine(pen, at(cx, groundY, -half, y, s), at(cx, groundY, half, y, s), color.fade(0.8f), pen.strokeWidth * 0.9f)
        roughLine(pen, at(cx, groundY, -half, y, s), at(cx, groundY, half - 3.4f, y - 20f, s), color.fade(0.5f), pen.strokeWidth * 0.7f)
    }
    roughLine(pen, at(cx, groundY, -26f, -80f, s), at(cx, groundY, 26f, -80f, s), color, pen.strokeWidth * 1.6f)
    return 80f * s
}

fun DrawScope.drawPlane(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    angle: Float,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 60f
    rotate(angle, Offset(cx, cy)) {
        hachureFill(pen, Shapes.PlaneBody, Offset(cx, cy), s, tint.fade(0.5f))
        roughPath(pen, Shapes.PlaneBody, Offset(cx, cy), s, color)
        roughPath(pen, Shapes.PlaneFold, Offset(cx, cy), s, color.fade(0.7f), pen.strokeWidth * 0.8f)
    }
}

/** A clock face; the hands advance with [timeMs]. */
fun DrawScope.drawClock(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    r: Float,
    timeMs: Long,
    color: Color = pen.color,
) {
    val c = Offset(cx, cy)
    roughCircle(pen, c, r, color, pen.strokeWidth * 1.1f)
    val minute = (timeMs / 1000f) * (2f * PI.toFloat() / 6f) - PI.toFloat() / 2f
    val hour = minute / 12f
    roughLine(pen, c, Offset(cx + cos(minute) * r * 0.78f, cy + sin(minute) * r * 0.78f), color)
    roughLine(pen, c, Offset(cx + cos(hour) * r * 0.5f, cy + sin(hour) * r * 0.5f), color, pen.strokeWidth * 1.4f)
    for (i in 0..3) {
        val a = i * PI.toFloat() / 2f
        roughLine(pen, Offset(cx + cos(a) * r * 0.82f, cy + sin(a) * r * 0.82f), Offset(cx + cos(a) * r * 0.95f, cy + sin(a) * r * 0.95f), color.fade(0.7f), pen.strokeWidth * 0.7f)
    }
}

/** A mischievous gremlin with big ears; [snip] 0..1 opens and closes the scissors in its hand. */
fun DrawScope.drawGremlin(
    pen: RoughPen,
    cx: Float,
    groundY: Float,
    size: Float,
    snip: Float,
    faceRight: Boolean,
    tint: Color,
    color: Color = pen.color,
) {
    val s = size / 100f
    val f = if (faceRight) 1f else -1f
    val head = Offset(cx, groundY - 62f * s)
    roughEllipse(pen, Offset(cx, groundY - 30f * s), 14f * s, 20f * s, color)
    roughCircle(pen, head, 13f * s, color, pen.strokeWidth * 1.1f)
    roughCircle(pen, at(head.x, head.y, -15f * f, -4f, s), 7f * s, color)
    roughCircle(pen, at(head.x, head.y, 15f * f, -4f, s), 7f * s, color)
    drawCircle(tint, 2.4f * s, at(head.x, head.y, 3f * f, -2f, s))
    drawCircle(tint, 2.4f * s, at(head.x, head.y, 9f * f, -2f, s))
    roughLine(pen, at(head.x, head.y, 1f * f, 6f, s), at(head.x, head.y, 9f * f, 5f, s), color)
    roughLine(pen, at(head.x, head.y, 3f * f, 6f, s), at(head.x, head.y, 4f * f, 9f, s), color.fade(0.8f), pen.strokeWidth * 0.8f)
    roughLine(pen, at(cx, groundY, -4f * f, -14f, s), at(cx, groundY, -10f * f, 0f, s), color)
    roughLine(pen, at(cx, groundY, 4f * f, -14f, s), at(cx, groundY, 10f * f, 0f, s), color)
    val hand = at(cx, groundY, 26f * f, -52f, s)
    roughLine(pen, at(cx, groundY, 6f * f, -44f, s), hand, color)
    roughLine(pen, at(cx, groundY, -6f * f, -44f, s), at(cx, groundY, -22f * f, -34f, s), color.fade(0.7f))
    val open = 10f + 26f * snip
    rotate(-open * f, hand) { roughLine(pen, hand, at(hand.x, hand.y, 18f * f, 0f, s), tint, pen.strokeWidth * 1.3f) }
    rotate(open * f, hand) { roughLine(pen, hand, at(hand.x, hand.y, 18f * f, 0f, s), tint, pen.strokeWidth * 1.3f) }
}

/** A short straight arrow from [from] to [to]. */
fun DrawScope.drawArrow(
    pen: RoughPen,
    from: Offset,
    to: Offset,
    color: Color,
    head: Float = 7f,
) {
    roughLine(pen, from, to, color, pen.strokeWidth * 1.2f)
    val dx = to.x - from.x
    val dy = to.y - from.y
    val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
    val ux = dx / len
    val uy = dy / len
    drawLine(color, to, Offset(to.x - ux * head - uy * head * 0.5f, to.y - uy * head + ux * head * 0.5f), pen.strokeWidth * 1.2f, StrokeCap.Round)
    drawLine(color, to, Offset(to.x - ux * head + uy * head * 0.5f, to.y - uy * head - ux * head * 0.5f), pen.strokeWidth * 1.2f, StrokeCap.Round)
}

/** A rain streak. */
fun DrawScope.drawDrop(
    pen: RoughPen,
    x: Float,
    y: Float,
    len: Float,
    color: Color,
) {
    drawLine(color, Offset(x, y), Offset(x - len * 0.25f, y + len), pen.strokeWidth * 0.9f, StrokeCap.Round)
}

/** A puff of dust: [t] 0..1 expands and fades three scribbled rings. */
fun DrawScope.drawDust(
    pen: RoughPen,
    x: Float,
    y: Float,
    size: Float,
    t: Float,
    color: Color,
) {
    if (t <= 0f || t >= 1f) return
    for (i in 0..2) {
        val dx = (i - 1) * size * (0.5f + t)
        roughCircle(pen, Offset(x + dx, y - t * size * (0.4f + 0.2f * i)), size * (0.12f + 0.16f * t), color.fade(1f - t), pen.strokeWidth * 0.8f)
    }
}

/** Ground line with a few scribbled tick marks, fading toward both ends. */
fun DrawScope.drawGround(
    pen: RoughPen,
    y: Float,
    x0: Float,
    x1: Float,
    color: Color = pen.color,
) {
    val mid = (x0 + x1) / 2f
    roughLine(pen, Offset(x0, y), Offset(mid, y), color.fade(0.5f), pen.strokeWidth * 0.9f)
    roughLine(pen, Offset(mid, y), Offset(x1, y), color.fade(0.5f), pen.strokeWidth * 0.9f)
    var x = x0 + 18f
    while (x < x1 - 8f) {
        roughLine(pen, Offset(x, y + 3f), Offset(x - 8f, y + 9f), color.fade(0.28f), pen.strokeWidth * 0.7f)
        x += 46f
    }
}

/**
 * A hand lantern whose body is centred on (cx, cy): a ring handle, a caged box and a flame. [flicker] 0..1 breathes
 * the flame and the three soft halos, which are filled discs in [glow] (a lit patch of ground, not a drawn outline).
 */
fun DrawScope.drawLantern(
    pen: RoughPen,
    cx: Float,
    cy: Float,
    size: Float,
    flicker: Float,
    glow: Color,
    color: Color = pen.color,
) {
    val w = size * 0.46f
    val h = size * 0.62f
    val breathe = 0.85f + 0.3f * flicker
    drawCircle(glow.fade(0.07f), size * 1.9f * breathe, Offset(cx, cy))
    drawCircle(glow.fade(0.11f), size * 1.15f * breathe, Offset(cx, cy))
    drawCircle(glow.fade(0.2f), size * 0.62f * breathe, Offset(cx, cy))
    roughRect(pen, Offset(cx - w / 2f, cy - h / 2f), Size(w, h), color, pen.strokeWidth)
    roughLine(pen, Offset(cx - w * 0.3f, cy - h / 2f), Offset(cx, cy - h / 2f - size * 0.2f), color)
    roughLine(pen, Offset(cx, cy - h / 2f - size * 0.2f), Offset(cx + w * 0.3f, cy - h / 2f), color)
    roughLine(pen, Offset(cx - w / 2f - 1f, cy + h / 2f), Offset(cx + w / 2f + 1f, cy + h / 2f), color, pen.strokeWidth * 1.4f)
    drawCircle(glow, size * 0.1f * breathe, Offset(cx, cy + h * 0.1f))
}

/**
 * A telescope: three tapering tubes from the eyepiece at ([x], [y]) along [angleDeg] (0 is +x, negative is up),
 * a lens ring at the far end and a glint on it ([glint] 0..1).
 */
fun DrawScope.drawSpyglass(
    pen: RoughPen,
    x: Float,
    y: Float,
    length: Float,
    angleDeg: Float,
    glint: Float,
    glass: Color,
    color: Color = pen.color,
) {
    val origin = Offset(x, y)
    rotate(angleDeg, origin) {
        val cuts = floatArrayOf(0f, 0.34f, 0.68f, 1f)
        val heights = floatArrayOf(length * 0.12f, length * 0.17f, length * 0.23f)
        for (i in 0..2) {
            val a = x + cuts[i] * length
            val b = x + cuts[i + 1] * length
            roughRect(pen, Offset(a, y - heights[i] / 2f), Size(b - a, heights[i]), color, pen.strokeWidth)
        }
        val tip = Offset(x + length, y)
        roughLine(pen, Offset(tip.x, y - heights[2] * 0.62f), Offset(tip.x, y + heights[2] * 0.62f), color, pen.strokeWidth * 1.5f)
        if (glint > 0f) {
            roughLine(pen, Offset(tip.x + 3f, y - heights[2] * 0.4f), Offset(tip.x + 9f, y - heights[2] * 0.9f), glass.fade(glint), pen.strokeWidth * 1.3f)
        }
    }
}
