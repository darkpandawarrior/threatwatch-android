package io.github.darkpandawarrior.threatwatch.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Three voices, all system fonts so the APK ships no font files and renders identically offline:
 * a heavy serif for headlines (the newsroom masthead voice that makes a feed feel editorial),
 * the default sans for reading, and monospace for data (TLP labels, CVE ids, counters).
 */
private val Display = FontFamily.Serif
private val Data = FontFamily.Monospace

internal val ThreatTypography: Typography =
    Typography().run {
        copy(
            displayLarge = displayLarge.copy(fontFamily = Display, fontWeight = FontWeight.Black),
            displayMedium = displayMedium.copy(fontFamily = Display, fontWeight = FontWeight.Black),
            displaySmall = displaySmall.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold),
            headlineLarge = headlineLarge.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
            headlineMedium = headlineMedium.copy(fontFamily = Display, fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
            headlineSmall = headlineSmall.copy(fontFamily = Display, fontWeight = FontWeight.Bold),
            titleLarge = titleLarge.copy(fontFamily = Display, fontWeight = FontWeight.Bold),
            titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
            labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
            labelMedium = labelMedium.copy(fontFamily = Data, fontWeight = FontWeight.Medium),
            labelSmall = labelSmall.copy(fontFamily = Data, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp),
        )
    }

/** Mono caption for ids, hashes and counters; [TextStyle] so call sites can still override colour. */
val DataStyle: TextStyle = TextStyle(fontFamily = Data, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.3.sp)
