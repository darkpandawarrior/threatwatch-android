package io.github.darkpandawarrior.threatwatch.core.designsystem.testing

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.darkpandawarrior.threatwatch.core.designsystem.ThreatWatchTheme
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode

/**
 * The app theme with the three knobs a UI or screenshot test turns: which face, how large the user's font is, and
 * whether motion is reduced. Reduced motion is the default so every sketch holds its key pose and a screenshot is
 * stable. It sits beside the previews on purpose: one wrapper, used by tests, previews and the Roborazzi galleries.
 */
@Composable
fun TestTheme(
    themeMode: ThemeMode = ThemeMode.Dark,
    fontScale: Float = 1f,
    reduced: Boolean = true,
    content: @Composable () -> Unit,
) {
    ThreatWatchTheme(themeMode = themeMode) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalReducedMotion provides reduced,
            LocalDensity provides Density(density.density, fontScale),
        ) {
            Surface { content() }
        }
    }
}
