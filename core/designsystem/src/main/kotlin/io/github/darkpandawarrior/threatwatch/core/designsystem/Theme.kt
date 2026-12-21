package io.github.darkpandawarrior.threatwatch.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFF4DD0E1),
        onPrimary = Color(0xFF00363D),
        secondary = Color(0xFFFFB74D),
        background = Color(0xFF0E1317),
        surface = Color(0xFF131A20),
        surfaceVariant = Color(0xFF1E2830),
        error = Color(0xFFFF6E6E),
    )

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF006874),
        secondary = Color(0xFF8A5100),
        error = Color(0xFFBA1A1A),
    )

/** App-wide Material 3 theme; the dark palette is the designed-first one. */
@Composable
fun ThreatWatchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
