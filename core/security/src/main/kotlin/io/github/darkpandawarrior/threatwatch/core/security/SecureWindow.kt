package io.github.darkpandawarrior.threatwatch.core.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Sets `FLAG_SECURE` on the host window while [enabled] and this composable is in the composition.
 *
 * `FLAG_SECURE` blocks screenshots, screen recording and casting, and blanks the recents-screen
 * thumbnail. On dispose (or when [enabled] flips) the flag goes back to what it was when this effect
 * started, so a protected screen does not leave the rest of the app locked, and an outer secure screen
 * stays secure when an inner one closes. Effects are applied and disposed in stack order, which is what
 * makes "restore the previous value" correct for nesting.
 */
@Composable
fun SecureWindow(enabled: Boolean) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity, enabled) {
        val window = activity?.window
        if (window == null || !enabled) return@DisposableEffect onDispose { }
        val wasSecure = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!wasSecure) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
