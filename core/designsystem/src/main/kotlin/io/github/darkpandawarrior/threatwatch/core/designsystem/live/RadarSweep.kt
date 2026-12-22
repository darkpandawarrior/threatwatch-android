package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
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

/** One name on the radar: how many stories it is in sets its size. */
@Immutable
data class RadarBlip(
    val count: Int,
    val color: Color,
)

private const val TURN_MS = 6_000L
private const val GOLDEN_DEGREES = 137.5f

/** A sweeping radar with one dot per blip, sized by its count. [description] is all TalkBack hears; null hides it. */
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
    Canvas(modifier.clearAndSetSemantics { if (description != null) contentDescription = description }) {
        clock.frame
        val radius = size.minDimension / 2f - 4.dp.toPx()
        if (radius <= 0f) return@Canvas
        listOf(1f, 0.66f, 0.33f).forEach { drawCircle(ring, radius * it, style = Stroke(1.dp.toPx())) }
        val beam = if (clock.still) null else (clock.playMs % TURN_MS) * 360f / TURN_MS
        if (beam != null) sweep(beam, radius, accent)
        blips.forEachIndexed { i, blip ->
            val angle = (i * GOLDEN_DEGREES) % 360f
            val out = radius * (0.34f + 0.54f * ((i * 3 % 7) / 6f))
            val at = center + Offset(cos(angle.toRadians()), sin(angle.toRadians())) * out
            // Bright just after the beam has passed, fading over half a turn.
            val lit = beam?.let { (1f - ((it - angle + 360f) % 360f) / 180f).coerceAtLeast(0f) } ?: 0f
            val dot = (4.dp.toPx() + 6.dp.toPx() * sqrt(blip.count / most.toFloat())) * (1f + 0.25f * lit)
            drawCircle(blip.color.copy(alpha = 0.7f + 0.3f * lit), dot, at)
        }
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
