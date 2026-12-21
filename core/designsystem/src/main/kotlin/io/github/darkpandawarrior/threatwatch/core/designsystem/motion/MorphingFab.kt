package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.star

/**
 * A FAB that pops in by morphing: a soft star (a "cookie") relaxes into a circle while it scales up,
 * and morphs back out when [visible] turns false. Under reduced motion it just appears and disappears.
 * The morph runs on `graphics-shapes`, the engine behind Material 3's own `MaterialShapes`.
 */
@Composable
fun MorphingFab(
    visible: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = motionSpatialSpring(reduced),
        label = "fabMorph",
    )
    if (progress <= 0.001f && !visible) return
    val morph = remember { fabMorph() }
    val shape = remember(progress) { MorphShape(morph, progress.coerceIn(0f, 1f)) }
    FloatingActionButton(
        onClick = onClick,
        shape = shape,
        modifier =
            modifier.graphicsLayer {
                scaleX = progress
                scaleY = progress
                rotationZ = (1f - progress.coerceIn(0f, 1f)) * -90f
            },
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

private fun fabMorph(): Morph {
    val cookie = RoundedPolygon.star(numVerticesPerRadius = 8, innerRadius = 0.78f, rounding = CornerRounding(0.25f)).normalized()
    val circle = RoundedPolygon.circle(numVertices = 8).normalized()
    return Morph(cookie, circle)
}

/** Draws [morph] at [progress] (0 = start polygon, 1 = end polygon) scaled to the node's size. */
private class MorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        val cubics = morph.asCubics(progress)
        path.moveTo(cubics.first().anchor0X * size.width, cubics.first().anchor0Y * size.height)
        for (c in cubics) {
            path.cubicTo(
                c.control0X * size.width,
                c.control0Y * size.height,
                c.control1X * size.width,
                c.control1Y * size.height,
                c.anchor1X * size.width,
                c.anchor1Y * size.height,
            )
        }
        path.close()
        return Outline.Generic(path)
    }
}
