package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.runtime.compositionLocalOf

/**
 * Two facts about the whole window that a screen needs so it keeps to the placement rule (one full scene, one
 * mini): while the splash sketch is up no other full scene may draw, and while the session refreshes the
 * shield mini owns the mini slot. The app shell provides them; a screen only reads them.
 */
val LocalSplashVisible = compositionLocalOf { false }

val LocalSessionRefreshing = compositionLocalOf { false }
