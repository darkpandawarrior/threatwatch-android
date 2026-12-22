package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Status tones for pills, badges and timelines. Theme-independent on purpose, so previews and
 * non-composable code can reach them. Adapted from the author's earlier code.
 */
object StatusColors {
    val Success = Color(0xFF1E9E6A) // done / ready
    val Warning = Color(0xFFB57900) // gated / attention
    val Danger = Color(0xFFCE3B3B) // failed / error
    val Neutral = Color(0xFF8A8894) // pending / coming soon
    val Info = Color(0xFF3B6FCE) // informational / simulated
}

/** Public handle on [StatusColors] so feature code picks a tone without touching a hex. */
enum class StatusTone(
    val color: Color,
) {
    Success(StatusColors.Success),
    Warning(StatusColors.Warning),
    Danger(StatusColors.Danger),
    Neutral(StatusColors.Neutral),
    Info(StatusColors.Info),
}

/** Share of the surface's `onSurface` blended into a tone for label text; see [StatusPill]. */
private const val LabelBlend = 0.5f

/**
 * The tone shifted toward [onSurface] so small label text reaches WCAG 4.5:1 on its own 14% tint,
 * which the raw tones miss. `PaletteContrastTest` checks this on `surface` in both schemes. The dot
 * and tint keep the pure tone.
 */
fun Color.asLabelOn(onSurface: Color): Color = lerp(this, onSurface, LabelBlend)
