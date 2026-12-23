package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.FigureJoints
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Hat
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Pose
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.Poses
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.RoughPen
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawLantern
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.drawStickFigure
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatDarkColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatLightColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.sectionColor
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** Stories closer together than this would overlap on the rim, so they step inwards. About 56 minutes. */
private const val SAME_SLOT = 14f
private const val PER_SLOT = 3
private const val SIDE = 48f

/** Where one dot goes: degrees round the face, and how many steps in from the rim. */
internal data class DialSpot(
    val degrees: Float,
    val step: Int,
)

/**
 * A dot per time in [at], which must be sorted by wall clock. A dot keeps its own angle unless it is the fourth or
 * later of a slot, when it moves one dot along so that none is drawn on top of another.
 * ponytail: slots do not wrap, so a story just before midnight and one just after can share a spot.
 */
internal fun dialSpots(
    at: List<Instant>,
    zone: ZoneId,
): List<DialSpot> {
    var slot = 0f
    var held = 0
    return at.map {
        val degrees = DialMath.degrees(DialMath.dayFraction(it, zone))
        if (held == 0 || degrees - slot >= SAME_SLOT) {
            slot = degrees
            held = 0
        }
        val column = held / PER_SLOT
        val spot = DialSpot(if (column == 0) degrees else slot + column * SAME_SLOT, held % PER_SLOT)
        held++
        spot
    }
}

/**
 * The watch dial as a still picture, for a notification: the 24 hour face with midnight at the top, a dot for each
 * story at the hour it came out in its section's colour, and the guard in the middle with his lantern. It holds no
 * text. It is drawn on its own disc, so it reads on a shade of either theme. Not a composable: call it off the
 * main thread.
 */
fun alertDial(
    stories: List<Pair<Instant, String>>,
    zone: ZoneId,
    dark: Boolean,
    sizePx: Int,
): ImageBitmap {
    val bitmap = ImageBitmap(sizePx, sizePx)
    // One dp here is 1/48 of the picture, the size Android shows a notification's large icon at.
    val density = Density(sizePx / SIDE)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(sizePx.toFloat(), sizePx.toFloat())) {
        face(stories.sortedBy { DialMath.dayFraction(it.first, zone) }, zone, dark)
    }
    return bitmap
}

private fun DrawScope.face(
    stories: List<Pair<Instant, String>>,
    zone: ZoneId,
    dark: Boolean,
) {
    val colors = if (dark) ThreatDarkColors else ThreatLightColors
    val rim = 20.dp.toPx()
    drawCircle(colors.surfaceContainerHigh, size.minDimension / 2f)
    drawCircle(colors.outlineVariant, rim, style = Stroke(1.dp.toPx()))
    // Midnight, six, noon and six. Midnight is the long one.
    repeat(4) { quarter ->
        val degrees = quarter * 90f - 90f
        val length = if (quarter == 0) 5.dp.toPx() else 2.5.dp.toPx()
        drawLine(colors.outline, on(degrees, rim), on(degrees, rim - length), 1.5.dp.toPx())
    }
    val spots = dialSpots(stories.map { it.first }, zone)
    stories.zip(spots).forEach { (story, spot) ->
        val color = sectionColor(story.second, dark) ?: colors.onSurfaceVariant
        drawCircle(color, 2.6.dp.toPx(), on(spot.degrees, rim - spot.step * 5.dp.toPx()))
    }
    guard(colors.onSurface, colors.primary)
}

private fun DrawScope.guard(
    ink: Color,
    lamp: Color,
) {
    val pen = RoughPen(ink)
    pen.strokeWidth = 1.5.dp.toPx()
    pen.roughness = 0.3f
    val pose = Pose(Poses.Idle.v.copyOf())
    pose.v[Pose.F_UP] = 58f
    pose.v[Pose.F_FORE] = 22f
    val joints = FigureJoints()
    val height = 17.dp.toPx()
    drawStickFigure(pen, pose, joints, center.x - 1.dp.toPx(), center.y + height / 2f, height, true, hat = Hat.Cap)
    val lantern = 5.dp.toPx()
    drawLantern(pen, joints.frontHandX, joints.frontHandY + lantern / 2f, lantern, 0.5f, lamp, ink)
}

private fun DrawScope.on(
    degrees: Float,
    out: Float,
): Offset {
    val radians = Math.toRadians(degrees.toDouble()).toFloat()
    return center + Offset(cos(radians) * out, sin(radians) * out)
}
