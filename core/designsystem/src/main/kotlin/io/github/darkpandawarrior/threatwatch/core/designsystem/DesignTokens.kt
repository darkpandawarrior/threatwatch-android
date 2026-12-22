package io.github.darkpandawarrior.threatwatch.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Shared spacing (a 4dp scale), shape and size values, adapted from the author's earlier code and trimmed to what
 * this app uses. Add a token here once a second screen needs it.
 */
object DesignTokens {
    object Spacing {
        val xs = 4.dp
        val s = 8.dp
        val m = 12.dp
        val l = 16.dp
        val xxl = 24.dp
        val huge = 32.dp

        /** Horizontal gutter of a full-width screen. */
        val screen = 16.dp
    }

    object Shape {
        val chip = RoundedCornerShape(10.dp)
        val card = RoundedCornerShape(16.dp)
        val badge = RoundedCornerShape(8.dp)
    }

    object Size {
        val iconInline = 16.dp
        val icon = 20.dp
        val iconXl = 28.dp
    }
}
