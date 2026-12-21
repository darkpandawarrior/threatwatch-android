package io.github.darkpandawarrior.threatwatch

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.designsystem.ThreatWatchTheme
import io.github.darkpandawarrior.threatwatch.core.domain.AlertLinkBus
import javax.inject.Inject

/**
 * `singleTop` so a notification tap while the app is open arrives in [onNewIntent] instead of stacking a second
 * activity. Every way a tap can arrive is reduced to one [AlertLinkBus] publish; the navigation host acts on it.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var alertLinks: AlertLinkBus

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before super: swaps the splash theme for Theme.ThreatWatch once the first frame is ready.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: after rotation or process restore `intent` is still the original launcher
        // intent, and publishing it again would navigate to the alert a second time.
        if (savedInstanceState == null) publish(intent)
        setContent { ThreatWatchTheme { AppRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        publish(intent)
    }

    private fun publish(intent: Intent?) {
        AlertLinks.from(intent)?.let(alertLinks::publish)
    }
}
