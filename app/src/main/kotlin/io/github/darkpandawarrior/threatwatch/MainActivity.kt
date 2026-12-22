package io.github.darkpandawarrior.threatwatch

import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricPrompt
import androidx.biometric.registerForAuthenticationResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppPrefs
import io.github.darkpandawarrior.threatwatch.core.designsystem.R as DesignR
import io.github.darkpandawarrior.threatwatch.core.designsystem.ThreatWatchTheme
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.ProvideMotionClock
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LocalCompactCards
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LockScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.StartScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import io.github.darkpandawarrior.threatwatch.core.domain.AlertLinkBus
import io.github.darkpandawarrior.threatwatch.launch.LaunchLinks
import io.github.darkpandawarrior.threatwatch.lock.AppLock
import io.github.darkpandawarrior.threatwatch.lock.HideFromRecents
import javax.inject.Inject

/**
 * `singleTop` so a notification tap while the app is open arrives in [onNewIntent] instead of stacking a second
 * activity. A notification tap is reduced to one [AlertLinkBus] publish and an app shortcut or widget tap to one
 * [LaunchLinks] target; the navigation host acts on whichever arrived.
 *
 * With the app lock on, the whole app is swapped for [LockScreen] until the user proves who they are. The navigation
 * host is not composed meanwhile, so a tapped alert stays in the bus and opens after the unlock.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var alertLinks: AlertLinkBus

    @Inject lateinit var appLock: AppLock

    private val shell: ShellViewModel by viewModels()

    private var screenLockSet by mutableStateOf(false)

    // A field, so the result still arrives after the activity is recreated.
    private val authenticator =
        registerForAuthenticationResult { result ->
            when (result) {
                is AuthenticationResult.Success -> shell.onAuthSucceeded()
                is AuthenticationResult.Error -> shell.onAuthFailed(result.errString.toString().takeUnless { result.errorCode in CANCELLED })
                is AuthenticationResult.CustomFallbackSelected -> Unit
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before super: swaps the splash theme for Theme.ThreatWatch once the first frame is ready. It holds until
        // the stored theme is known, so a Light user never sees a dark first frame, and on a cold start from an alert
        // until the alert screen is there.
        installSplashScreen().setKeepOnScreenCondition { shell.prefs.value == null || shell.openingAlert }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: after rotation or process restore `intent` is still the original launcher
        // intent, and publishing it again would navigate to the alert a second time. Recents does the same after
        // the activity was finished (Back, up to Android 11): no saved state, and the old intent replayed.
        val replayed = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !replayed) publish(intent)
        // An alert still waiting (behind the lock screen, say) when the process was killed.
        savedInstanceState?.getString(KEY_PENDING_ALERT)?.let(AlertLinks::fromUri)?.let(alertLinks::publish)
        val coldStart = savedInstanceState == null
        setContent {
            val loaded by shell.prefs.collectAsStateWithLifecycle()
            val prefs = loaded
            val dark = ThemeMode.fromName(prefs?.themeMode).resolveDark()
            // The default "auto" bar style follows the SYSTEM theme, so with an app theme that differs the status
            // icons would be unreadable. Re-applied whenever the resolved theme changes.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(NAV_LIGHT_SCRIM, NAV_DARK_SCRIM) { dark },
                )
                onDispose { }
            }
            ThreatWatchTheme(darkTheme = dark, dynamicColor = prefs?.wallpaperColors == true, reduceMotion = prefs?.reduceMotion == true) {
                // One clock for every moving part, woken by a touch anywhere in this window.
                ProvideMotionClock { if (prefs != null) Content(prefs, coldStart) }
            }
        }
    }

    @Composable
    private fun Content(
        prefs: AppPrefs,
        coldStart: Boolean,
    ) {
        // Without a screen lock there is nothing to ask for, so the app opens rather than shutting its owner out.
        val lockOn = prefs.appLock && screenLockSet
        HideFromRecents(lockOn)
        // Keeps the navigation stack and each screen's saved state while the lock screen stands in for the app.
        val app = rememberSaveableStateHolder()
        // The splash sketch is for a cold start straight into the app; after the lock screen it would only be a delay.
        var splash by rememberSaveable { mutableStateOf(coldStart) }
        if (lockOn && !appLock.unlocked) {
            var prompted by rememberSaveable { mutableStateOf(false) }
            SideEffect { splash = false }
            LifecycleResumeEffect(Unit) {
                if (!prompted) {
                    prompted = true
                    authenticate(DesignR.string.lock_prompt_title, lockSetting = null)
                }
                onPauseOrDispose { }
            }
            LockScreen(onUnlock = { authenticate(DesignR.string.lock_prompt_title, lockSetting = null) }, error = shell.authError)
        } else {
            app.SaveableStateProvider("app") {
                CompositionLocalProvider(LocalCompactCards provides prefs.compactCards) {
                    AppRoot(
                        shell = shell,
                        showSplash = splash,
                        startScreen = StartScreen.fromName(prefs.startScreen),
                        onLockChange = { on ->
                            authenticate(if (on) DesignR.string.lock_prompt_enable else DesignR.string.lock_prompt_disable, lockSetting = on)
                        },
                    )
                }
            }
        }
    }

    private fun authenticate(
        @StringRes title: Int,
        lockSetting: Boolean?,
    ) {
        shell.onAuthRequested(lockSetting)
        // Weak biometrics or the screen lock: the one combination every supported version accepts, and enough for a
        // gate on the screen that protects no key.
        authenticator.launch(
            AuthenticationRequest.biometricRequest(getString(title), AuthenticationRequest.Biometric.Fallback.DeviceCredential) {
                setMinStrength(AuthenticationRequest.Biometric.Strength.Class2)
            },
        )
    }

    override fun onStart() {
        screenLockSet = getSystemService(KeyguardManager::class.java).isDeviceSecure
        // Before super, so the first frame after a return is already the lock screen.
        appLock.onStart(SystemClock.elapsedRealtime())
        super.onStart()
    }

    override fun onStop() {
        super.onStop()
        val seconds = shell.prefs.value?.lockAfterSeconds ?: AppPrefs.DEFAULT_LOCK_AFTER_SECONDS
        if (!isChangingConfigurations) appLock.onStop(SystemClock.elapsedRealtime(), seconds * 1_000L)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        alertLinks.target.value?.let { outState.putString(KEY_PENDING_ALERT, AlertLinks.uri(it).toString()) }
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

        const val KEY_PENDING_ALERT = "pending_alert"

        val CANCELLED = setOf(BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_CANCELED)
    }

    private fun publish(intent: Intent?) {
        AlertLinks.from(intent)?.let(alertLinks::publish)
        LaunchLinks.from(intent)?.let(shell::onLaunchTarget)
    }
}
