package io.github.darkpandawarrior.threatwatch.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.darkpandawarrior.threatwatch.core.model.Tlp

/**
 * Colours that have no Material role slot: status states, the accent glow, raised-surface and border
 * tokens. Provided once by `ThreatWatchTheme`, read through [ThreatColors] so screens never hard-code a hex.
 * Shape adapted from the toolkit's `SemanticColors`; the multi-variant machinery stayed behind.
 */
@Immutable
data class SemanticColors(
    val warning: Color,
    val danger: Color,
    val info: Color,
    val success: Color,
    val ransomware: Color,
    val accentGlow: Color,
    val border: Color,
    val surfaceRaised: Color,
    /** Dark schemes paint a soft glow on raised and highlighted surfaces; light schemes do not. */
    val useGlow: Boolean,
)

internal val DarkSemanticColors =
    SemanticColors(
        warning = Color(0xFFFFB454),
        danger = Color(0xFFFF6B6B),
        info = Color(0xFF6FB8FF),
        success = Color(0xFF4BE3A0),
        ransomware = Color(0xFFFF4D8D),
        accentGlow = Color(0xFF5CE1E6),
        border = Color(0xFF2C3A45),
        surfaceRaised = Color(0xFF1B2733),
        useGlow = true,
    )

internal val LightSemanticColors =
    SemanticColors(
        warning = Color(0xFF8A5100),
        danger = Color(0xFFBA1A1A),
        info = Color(0xFF0B5FA5),
        success = Color(0xFF0A6E4C),
        ransomware = Color(0xFFB4005F),
        accentGlow = Color(0xFF006874),
        border = Color(0xFFBFC8CD),
        surfaceRaised = Color(0xFFE4EAED),
        useGlow = false,
    )

val LocalSemanticColors: ProvidableCompositionLocal<SemanticColors> = staticCompositionLocalOf { DarkSemanticColors }

/** `ThreatColors.warning` mirrors the ergonomics of `MaterialTheme.colorScheme.primary`. */
object ThreatColors {
    val warning: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.warning
    val danger: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.danger
    val info: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.info
    val success: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.success
    val ransomware: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.ransomware
    val accentGlow: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.accentGlow
    val border: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.border
    val surfaceRaised: Color @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.surfaceRaised
    val useGlow: Boolean @Composable @ReadOnlyComposable get() = LocalSemanticColors.current.useGlow
    val accent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
}

/**
 * Traffic Light Protocol colours. The protocol defines them for a black background, so the TLP badge
 * is always drawn on [TlpBlack] in both themes (the convention analysts expect), and these never vary.
 */
object TlpColors {
    val TlpBlack = Color(0xFF000000)
    val Clear = Color(0xFFFFFFFF)
    val Green = Color(0xFF33FF00)
    val Amber = Color(0xFFFFC000)
    val Red = Color(0xFFFF2B2B)
    val Unknown = Color(0xFF9AA5AD)

    fun of(tlp: Tlp): Color =
        when (tlp) {
            Tlp.Clear -> Clear
            Tlp.Green -> Green
            Tlp.Amber, Tlp.AmberStrict -> Amber
            Tlp.Red -> Red
            Tlp.Unknown -> Unknown
        }

    /** The wire label analysts know: `TLP:AMBER+STRICT`. */
    fun label(tlp: Tlp): String =
        when (tlp) {
            Tlp.Clear -> "TLP:CLEAR"
            Tlp.Green -> "TLP:GREEN"
            Tlp.Amber -> "TLP:AMBER"
            Tlp.AmberStrict -> "TLP:AMBER+STRICT"
            Tlp.Red -> "TLP:RED"
            Tlp.Unknown -> "TLP:?"
        }
}
