package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Whether decorative motion should be suppressed. `false` unless a parent supplies it, so previews and
 * tests see full motion unless they opt in.
 *
 * Opt in once, at the root, with the OS setting:
 * ```
 * ProvideReducedMotion { App() }
 * ```
 * Every primitive in `motion/` (shimmer, counter, ping, press scale, stagger) reads this local; an
 * explicit parameter on a primitive still wins.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * The platform's "reduce motion" preference: `ANIMATOR_DURATION_SCALE == 0` (the "Remove animations"
 * accessibility switch / developer option), observed live so toggling it needs no restart.
 */
@Composable
fun systemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var reduced by remember { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    reduced = read()
                }
            }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

/** Provides [LocalReducedMotion] to [content]; [reduced] defaults to the OS setting. */
@Composable
fun ProvideReducedMotion(
    reduced: Boolean = systemReducedMotion(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalReducedMotion provides reduced, content = content)
}
