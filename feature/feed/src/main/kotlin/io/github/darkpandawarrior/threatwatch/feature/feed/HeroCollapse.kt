package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/**
 * Drives a header that collapses as the list scrolls up and only re-expands once the list is back at its
 * top (the "exit until collapsed" pattern). [offsetPx] runs from 0 (fully open) to `-maxPx` (collapsed).
 * It is read in the layout phase by the header, so scrolling does not recompose anything.
 */
internal class HeroCollapse(val maxPx: Float) {
    var offsetPx by mutableFloatStateOf(0f)

    /** 0 = open, 1 = collapsed. */
    val fraction: Float get() = if (maxPx == 0f) 0f else (-offsetPx / maxPx).coerceIn(0f, 1f)

    val connection =
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y >= 0f) return Offset.Zero
                val next = (offsetPx + available.y).coerceIn(-maxPx, 0f)
                val consumed = next - offsetPx
                offsetPx = next
                return Offset(0f, consumed)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // Only what the list could not use (it is at the top) reopens the header.
                if (available.y <= 0f) return Offset.Zero
                val next = (offsetPx + available.y).coerceIn(-maxPx, 0f)
                val used = next - offsetPx
                offsetPx = next
                return Offset(0f, used)
            }
        }
}

@Composable
internal fun rememberHeroCollapse(maxPx: Float): HeroCollapse = remember(maxPx) { HeroCollapse(maxPx) }
