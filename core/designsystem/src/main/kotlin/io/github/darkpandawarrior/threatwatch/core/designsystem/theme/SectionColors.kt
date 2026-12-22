package io.github.darkpandawarrior.threatwatch.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private class Shade(
    val dark: Color,
    val light: Color,
)

/** One fixed colour per section, by the name the server sends. The name is always written beside it. */
private val SHADES =
    mapOf(
        "general threat activity" to Shade(Color(0xFF5FE0E6), Color(0xFF00636A)),
        "geopolitical / nation-state watch" to Shade(Color(0xFFC7A6FF), Color(0xFF5B3AA6)),
        "incidents and breaches" to Shade(Color(0xFF8FB7FF), Color(0xFF1D4FA8)),
        "law enforcement & takedowns" to Shade(Color(0xFF7FE0A8), Color(0xFF0A6641)),
        "notable vulnerabilities" to Shade(Color(0xFFF3C969), Color(0xFF7A5200)),
        "ransomware activity" to Shade(Color(0xFFFF8FA3), Color(0xFFA8003B)),
        "third-party / supply chain risk" to Shade(Color(0xFFFFA97A), Color(0xFF8F3D0A)),
    )

/** The colour of a section's name in the dark or light theme, or null for a section the app does not know. */
fun sectionColor(
    label: String,
    dark: Boolean,
): Color? = SHADES[label.lowercase()]?.let { if (dark) it.dark else it.light }

/** [sectionColor] for the theme on screen; an unknown section is neutral. */
@Composable
fun sectionColorOrNeutral(label: String): Color =
    sectionColor(label, MaterialTheme.colorScheme.surface.luminance() < 0.5f) ?: MaterialTheme.colorScheme.onSurfaceVariant
