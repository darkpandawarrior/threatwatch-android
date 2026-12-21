package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.runtime.compositionLocalOf

/**
 * Two facts about the whole window that a screen needs so it keeps to the placement rule (one full scene, one
 * mini): while an overlay (the splash sketch, the intro) owns the full scene no screen underneath may draw one, and
 * while the session refreshes the shield mini owns the mini slot. The app shell provides them; a screen only reads them.
 */
val LocalFullSceneBusy = compositionLocalOf { false }

val LocalSessionRefreshing = compositionLocalOf { false }
