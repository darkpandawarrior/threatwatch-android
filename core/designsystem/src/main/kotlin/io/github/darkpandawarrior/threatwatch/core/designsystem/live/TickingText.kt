package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * A line of text that changes with time. It is read and drawn in the draw phase, so it never recomposes. [sample] is
 * the widest it gets and sets the size; where that is wider than the room, the whole line shrinks to fit and is never
 * cut. TalkBack hears [description] (nothing when null), never each change.
 */
@Composable
fun TickingText(
    sample: String,
    style: TextStyle,
    description: String?,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    clock: MotionClock = rememberMotionClock(),
    text: () -> String,
) {
    val measurer = rememberTextMeasurer()
    val full = remember(sample, style, measurer) { measurer.measure(sample, style, softWrap = false, maxLines = 1).size }
    Spacer(
        modifier
            .layout { measurable, constraints ->
                val fit = if (full.width > constraints.maxWidth) constraints.maxWidth / full.width.toFloat() else 1f
                val width = (full.width * fit).roundToInt()
                val height = (full.height * fit).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(0, 0) }
            }.clearAndSetSemantics { if (description != null) contentDescription = description }
            .drawBehind {
                clock.frame
                val line = measurer.measure(text(), style, softWrap = false, maxLines = 1)
                val fit = minOf(1f, size.width / line.size.width.coerceAtLeast(1))
                scale(fit, Offset.Zero) { drawText(line, color) }
            },
    )
}
