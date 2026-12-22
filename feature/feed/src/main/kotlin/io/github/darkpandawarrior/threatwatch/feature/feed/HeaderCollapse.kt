package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * Drives a header that collapses as the list scrolls up and only re-expands once the list is back at its
 * top (the "exit until collapsed" pattern). [fraction] runs from 0 (open) to 1 (collapsed): a share rather than
 * a distance, so it holds when the header changes height. It is read in the layout phase only.
 */
internal class HeaderCollapse(fraction: Float = 0f) {
    var fraction by mutableFloatStateOf(fraction)

    /** The open height, set by [CollapsingHeader] as it measures. */
    var maxPx = 0f

    val connection =
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (available.y < 0f) scrollBy(available.y) else Offset.Zero

            // Only what the list could not use (it is at the top) reopens the header.
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (available.y > 0f) scrollBy(available.y) else Offset.Zero
        }

    /** Takes what it can of a scroll of [y] pixels and returns that. */
    private fun scrollBy(y: Float): Offset {
        if (maxPx == 0f) return Offset.Zero
        val before = fraction
        fraction = (before - y / maxPx).coerceIn(0f, 1f)
        return Offset(0f, (before - fraction) * maxPx)
    }

    companion object {
        val Saver = Saver<HeaderCollapse, Float>(save = { it.fraction }, restore = { HeaderCollapse(it) })
    }
}

/** Lays [content] out at its own height, moved up and cut off by what [collapse] has taken from it. */
@Composable
internal fun CollapsingHeader(
    collapse: HeaderCollapse,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.clipToBounds().layout { measurable, constraints ->
            val full = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            collapse.maxPx = full.height.toFloat()
            val height = (full.height * (1f - collapse.fraction)).roundToInt()
            layout(full.width, height) { full.placeRelative(0, height - full.height) }
        },
    ) { content() }
}
