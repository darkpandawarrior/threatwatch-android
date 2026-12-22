package io.github.darkpandawarrior.threatwatch

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.designsystem.ThreatWatchTheme
import io.github.darkpandawarrior.threatwatch.core.domain.AlertLinkBus
import io.github.darkpandawarrior.threatwatch.launch.LaunchLinks
import javax.inject.Inject

/**
 * `singleTop` so a notification tap while the app is open arrives in [onNewIntent] instead of stacking a second
 * activity. A notification tap is reduced to one [AlertLinkBus] publish and an app shortcut or widget tap to one
 * [LaunchLinks] target; the navigation host acts on whichever arrived.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var alertLinks: AlertLinkBus

    private val shell: ShellViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before super: swaps the splash theme for Theme.ThreatWatch once the first frame is ready. It holds until
        // the stored theme is known, so a Light user never sees a dark first frame.
        installSplashScreen().setKeepOnScreenCondition { !shell.ready.value }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: after rotation or process restore `intent` is still the original launcher
        // intent, and publishing it again would navigate to the alert a second time. Recents does the same after
        // the activity was finished (Back, up to Android 11): no saved state, and the old intent replayed.
        val replayed = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !replayed) publish(intent)
        val coldStart = savedInstanceState == null
        setContent {
            val mode by shell.themeMode.collectAsStateWithLifecycle()
            val dark = mode.resolveDark()
            // The default "auto" bar style follows the SYSTEM theme, so with an app theme that differs the status
            // icons would be unreadable. Re-applied whenever the resolved theme changes.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(NAV_LIGHT_SCRIM, NAV_DARK_SCRIM) { dark },
                )
                onDispose { }
            }
            ThreatWatchTheme(darkTheme = dark) { AppRoot(shell = shell, showSplash = coldStart) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        publish(intent)
    }

    private companion object {
        // The scrims enableEdgeToEdge() uses by default for the navigation bar.
        val NAV_LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val NAV_DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }

    private fun publish(intent: Intent?) {
        AlertLinks.from(intent)?.let(alertLinks::publish)
        LaunchLinks.from(intent)?.let(shell::onLaunchTarget)
    }
}
