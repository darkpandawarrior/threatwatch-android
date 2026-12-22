package io.github.darkpandawarrior.threatwatch.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** The dark palette, designed first: a near-black blue-grey canvas, cyan primary and selection, amber secondary, indigo tertiary. */
internal val ThreatDarkColors: ColorScheme =
    darkColorScheme(
        primary = Color(0xFF5CE1E6),
        onPrimary = Color(0xFF00363A),
        primaryContainer = Color(0xFF0B4A52),
        onPrimaryContainer = Color(0xFFBFF4FA),
        inversePrimary = Color(0xFF006874),
        secondary = Color(0xFFFFB454),
        onSecondary = Color(0xFF3E2600),
        // Material's selected fill, so it is the primary one: amber means "not current".
        secondaryContainer = Color(0xFF0B4A52),
        onSecondaryContainer = Color(0xFFBFF4FA),
        tertiary = Color(0xFF9FA8FF),
        onTertiary = Color(0xFF14196B),
        tertiaryContainer = Color(0xFF2D3470),
        onTertiaryContainer = Color(0xFFDDE0FF),
        background = Color(0xFF0B1014),
        onBackground = Color(0xFFE3EBF0),
        surface = Color(0xFF0F161C),
        onSurface = Color(0xFFE3EBF0),
        surfaceVariant = Color(0xFF1E2A33),
        onSurfaceVariant = Color(0xFFA4B3BD),
        surfaceTint = Color(0xFF5CE1E6),
        inverseSurface = Color(0xFFE3EBF0),
        inverseOnSurface = Color(0xFF1B2730),
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF5C0010),
        errorContainer = Color(0xFF7A1A24),
        onErrorContainer = Color(0xFFFFDAD8),
        outline = Color(0xFF6B7D89),
        outlineVariant = Color(0xFF5B6B78),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF28384A),
        surfaceDim = Color(0xFF0B1014),
        surfaceContainerLowest = Color(0xFF080C10),
        surfaceContainerLow = Color(0xFF121B22),
        surfaceContainer = Color(0xFF16202A),
        surfaceContainerHigh = Color(0xFF1B2733),
        surfaceContainerHighest = Color(0xFF223140),
    )

/** The light palette, tuned by hand: deep saturated accents on a cool daylight canvas. */
internal val ThreatLightColors: ColorScheme =
    lightColorScheme(
        primary = Color(0xFF006874),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFA8EEF6),
        onPrimaryContainer = Color(0xFF001F24),
        inversePrimary = Color(0xFF5CE1E6),
        secondary = Color(0xFF8A5100),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFA8EEF6),
        onSecondaryContainer = Color(0xFF001F24),
        tertiary = Color(0xFF4B55B5),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDFE0FF),
        onTertiaryContainer = Color(0xFF00006E),
        background = Color(0xFFF4F8FA),
        onBackground = Color(0xFF141C20),
        surface = Color(0xFFF9FCFD),
        onSurface = Color(0xFF141C20),
        surfaceVariant = Color(0xFFDCE4E8),
        onSurfaceVariant = Color(0xFF3F4A50),
        surfaceTint = Color(0xFF006874),
        inverseSurface = Color(0xFF293135),
        inverseOnSurface = Color(0xFFEBF2F5),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF6F7B82),
        outlineVariant = Color(0xFFBFC8CD),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFF9FCFD),
        surfaceDim = Color(0xFFD5DBDE),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF0F5F7),
        surfaceContainer = Color(0xFFEAF0F3),
        surfaceContainerHigh = Color(0xFFE4EAED),
        surfaceContainerHighest = Color(0xFFDEE4E7),
    )
