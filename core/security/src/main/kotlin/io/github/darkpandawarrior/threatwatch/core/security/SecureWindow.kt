package io.github.darkpandawarrior.threatwatch.core.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

/**
 * Sets `FLAG_SECURE` on the host window while [enabled] and this composable is in the composition.
 *
 * `FLAG_SECURE` blocks screenshots, screen recording and casting, and blanks the recents-screen
 * thumbnail. The callers do not close in the order they opened (a restricted story and the app lock are
 * independent), so they are counted: the flag goes away with the last one, and stays if something else
 * had set it before the first.
 */
@Composable
fun SecureWindow(enabled: Boolean) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity, enabled) {
        val window = activity?.window
        if (window == null || !enabled) return@DisposableEffect onDispose { }
        val hold = holds.getOrPut(window) { Hold(wasSecure = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) }
        hold.count++
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (--hold.count == 0) {
                holds.remove(window)
                if (!hold.wasSecure) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

private class Hold(
    val wasSecure: Boolean,
    var count: Int = 0,
)

// Main thread only, as effects are. Weak, so a destroyed activity's window is not kept.
private val holds = WeakHashMap<Window, Hold>()

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
