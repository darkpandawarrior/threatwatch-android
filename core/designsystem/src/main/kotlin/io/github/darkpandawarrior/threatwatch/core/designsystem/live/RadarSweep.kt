package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One name on the radar: how many stories it is in sets its size. A blank [name] is not written. */
@Immutable
data class RadarBlip(
    val count: Int,
    val color: Color,
    val name: String = "",
)

private const val TURN_MS = 6_000L
private const val GOLDEN_DEGREES = 137.5f
private const val LIT_GROWTH = 0.25f

/**
 * A sweeping radar with one dot per blip, sized by its count, with its name beside it where there is room; put the
 * blips that matter most first, as they are named first. [description] is all TalkBack hears; null hides it.
 */
@Composable
fun RadarSweep(
    blips: List<RadarBlip>,
    description: String?,
    modifier: Modifier = Modifier,
    clock: MotionClock = rememberMotionClock(),
) {
    val accent = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.outlineVariant
    val most = blips.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    val measurer = rememberTextMeasurer()
    val nameStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface)
    Spacer(
        modifier.clearAndSetSemantics { if (description != null) contentDescription = description }.drawWithCache {
            // Where everything sits changes only with the blips and the size, so it is worked out once for both.
            val middle = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - 4.dp.toPx()
            val angles = blips.indices.map { (it * GOLDEN_DEGREES) % 360f }
            val centres =
                blips.indices.map { i ->
                    val out = radius * (0.34f + 0.54f * ((i * 3 % 7) / 6f))
                    middle + Offset(cos(angles[i].toRadians()), sin(angles[i].toRadians())) * out
                }
            val dots = blips.map { 4.dp.toPx() + 6.dp.toPx() * sqrt(it.count / most.toFloat()) }
            val names = blips.map { measurer.measure(it.name, nameStyle, softWrap = false, maxLines = 1) }
            val spots =
                placeNames(
                    dots = centres.mapIndexed { i, at -> Rect(at, dots[i] * (1f + LIT_GROWTH)) },
                    names = names.map { Size(it.size.width.toFloat(), it.size.height.toFloat()) },
                    bounds = size,
                    gap = 4.dp.toPx(),
                )
            onDrawBehind {
                clock.frame
                if (radius <= 0f) return@onDrawBehind
                listOf(1f, 0.66f, 0.33f).forEach { drawCircle(ring, radius * it, style = Stroke(1.dp.toPx())) }
                val beam = if (clock.still) null else (clock.playMs % TURN_MS) * 360f / TURN_MS
                if (beam != null) sweep(beam, radius, accent)
                blips.forEachIndexed { i, blip ->
                    // Bright just after the beam has passed, fading over half a turn.
                    val lit = beam?.let { (1f - ((it - angles[i] + 360f) % 360f) / 180f).coerceAtLeast(0f) } ?: 0f
                    drawCircle(blip.color.copy(alpha = 0.7f + 0.3f * lit), dots[i] * (1f + LIT_GROWTH * lit), centres[i])
                    if (blip.name.isNotBlank()) spots[i]?.let { drawText(names[i], topLeft = it) }
                }
            }
        },
    )
}

/**
 * Where each dot's name goes: to its right, left, below or above, inside [bounds] and over no dot or earlier name.
 * Null when none of the four has room.
 */
internal fun placeNames(
    dots: List<Rect>,
    names: List<Size>,
    bounds: Size,
    gap: Float,
): List<Offset?> {
    val taken = dots.toMutableList()
    return dots.mapIndexed { i, dot ->
        val name = names[i]
        val level = dot.center.y - name.height / 2f
        val under = dot.center.x - name.width / 2f
        listOf(
            Offset(dot.right + gap, level),
            Offset(dot.left - gap - name.width, level),
            Offset(under, dot.bottom + gap),
            Offset(under, dot.top - gap - name.height),
        ).firstOrNull { at ->
            val box = Rect(at, name)
            box.left >= 0f && box.top >= 0f && box.right <= bounds.width && box.bottom <= bounds.height && taken.none { it.overlaps(box) }
        }?.also { taken += Rect(it, name) }
    }
}

/** A fading fan behind the beam at [degrees], and the beam itself from [inner] out. */
internal fun DrawScope.sweep(
    degrees: Float,
    radius: Float,
    color: Color,
    inner: Float = 0f,
) {
    rotate(degrees) {
        drawCircle(Brush.sweepGradient(0f to Color.Transparent, 0.75f to Color.Transparent, 1f to color.copy(alpha = 0.3f)), radius)
        drawLine(color, center + Offset(inner, 0f), center + Offset(radius, 0f), 1.5.dp.toPx())
    }
}

internal fun Float.toRadians() = this * (Math.PI.toFloat() / 180f)
