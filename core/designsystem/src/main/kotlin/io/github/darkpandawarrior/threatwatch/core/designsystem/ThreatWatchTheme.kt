package io.github.darkpandawarrior.threatwatch.core.designsystem

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ProvideReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.systemReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.DarkSemanticColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.LightSemanticColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.LocalSemanticColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatDarkColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatLightColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatTypography

private val ThreatShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

/**
 * App-wide theme: Material 3 Expressive (springy `MotionScheme.expressive()`), dark first ([ThemeMode.Default]).
 *
 * [dynamicColor] is off by default so the app shows its own palette; turn it on for wallpaper
 * colours on Android 12+. Threat-semantic colours (TLP, ransomware) are brand-fixed and unaffected.
 * Reduced motion follows the OS "Remove animations" switch, and [reduceMotion] turns it on whatever the OS says.
 */
@Composable
fun ThreatWatchTheme(
    themeMode: ThemeMode = ThemeMode.Default,
    dynamicColor: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    ThreatWatchTheme(themeMode.resolveDark(), dynamicColor, reduceMotion, content)
}

/** The same theme with the dark/light decision already made (previews, and the shell once it has resolved the mode). */
@Composable
fun ThreatWatchTheme(
    darkTheme: Boolean,
    dynamicColor: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme =
        when {
            useDynamic && darkTheme -> dynamicDarkColorScheme(context)
            useDynamic -> dynamicLightColorScheme(context)
            darkTheme -> ThreatDarkColors
            else -> ThreatLightColors
        }
    CompositionLocalProvider(LocalSemanticColors provides if (darkTheme) DarkSemanticColors else LightSemanticColors) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = ThreatShapes,
            typography = ThreatTypography,
        ) {
            ProvideReducedMotion(reduced = reduceMotion || systemReducedMotion(), content = content)
        }
    }
}
