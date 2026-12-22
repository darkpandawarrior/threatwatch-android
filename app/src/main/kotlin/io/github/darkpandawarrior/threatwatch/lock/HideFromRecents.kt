package io.github.darkpandawarrior.threatwatch.lock

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import io.github.darkpandawarrior.threatwatch.core.security.SecureWindow

/** Blanks the app's card in Recents. Before Android 13 the only way is FLAG_SECURE, which blocks screenshots too. */
@Composable
fun HideFromRecents(hide: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val activity = LocalActivity.current
        SideEffect { activity?.setRecentsScreenshotEnabled(!hide) }
    } else {
        SecureWindow(enabled = hide)
    }
}
