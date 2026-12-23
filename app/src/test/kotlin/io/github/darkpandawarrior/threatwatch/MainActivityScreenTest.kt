package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppPrefs
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * The real activity, shell and navigation host: the lock keeps its two promises (nothing of the app on screen while
 * locked, a tapped alert opens after the unlock), and a choice made in Settings applies and is saved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityScreenTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val alert = AlertTarget("8127922c-a1f5-47c1-ac3e-9886058a9dce", "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10")
    private val settings = AppSettings(app)

    @Before
    fun setUp() {
        // Still sketches, so the test clock can go idle.
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        runBlocking {
            settings.setOnboardingSeen(true)
            settings.setAppLock(true)
            settings.setLockAfterSeconds(60)
            settings.setStartScreen("Feed")
        }
    }

    private fun tap(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse(AlertLinks.uri(alert).toString())).setClass(app, MainActivity::class.java)

    private val launched = mutableListOf<ActivityController<MainActivity>>()

    private fun launch(intent: Intent = Intent(app, MainActivity::class.java)): ActivityController<MainActivity> =
        Robolectric.buildActivity(MainActivity::class.java, intent).setup().also(launched::add)

    @After
    fun close() {
        // A setting still being saved resumes on the main thread. Left queued it would block the store, which is one
        // per process, for every later test.
        shadowOf(Looper.getMainLooper()).idle()
        launched.forEach { it.close() }
    }

    private fun awaitText(text: String) = rule.waitUntil(TIMEOUT) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun assertGone(text: String) = assertEquals(0, rule.onAllNodesWithText(text).fetchSemanticsNodes().size, text)

    private fun ActivityController<MainActivity>.unlock() {
        rule.runOnUiThread { get().appLock.unlock() }
        rule.waitForIdle()
    }

    @Test
    fun `a locked app shows no content, keeps the tapped alert and opens it after the unlock`() {
        val activity = launch(tap())
        awaitText("ThreatWatch is locked")
        assertGone("Now")
        assertGone("Watches")
        assertEquals(alert, activity.get().alertLinks.target.value, "the alert waits")

        activity.unlock()

        awaitText("Open watch") // only the alerts screen offers it
        assertNull(activity.get().alertLinks.target.value, "opened, so no longer waiting")
        assertGone("ThreatWatch is locked")
    }

    @Test
    fun `it locks again only after the chosen time in the background`() {
        val activity = launch()
        awaitText("ThreatWatch is locked")
        activity.unlock()
        awaitText("Watches")
        rule.onNode(hasText("Watches") and isSelectable()).performClick()
        rule.waitForIdle()

        activity.pause().stop()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        activity.restart().start().resume()
        awaitText("Watches")
        assertGone("ThreatWatch is locked")

        activity.pause().stop()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))
        activity.restart().start().resume()
        awaitText("ThreatWatch is locked")
        assertGone("Watches")

        activity.unlock()
        awaitText("Watches")
        rule.onNode(hasText("Watches") and isSelectable()).assertIsSelected() // where the user was
    }

    @Test
    fun `an alert tapped after the app has locked again opens after the unlock`() {
        val activity = launch()
        awaitText("ThreatWatch is locked")
        activity.unlock()
        awaitText("Watches")
        activity.pause().stop()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))

        activity.newIntent(tap()).restart().start().resume()

        awaitText("ThreatWatch is locked")
        assertEquals(alert, activity.get().alertLinks.target.value, "the alert waits")
        activity.unlock()
        awaitText("Open watch")
    }

    @Test
    fun `an alert waiting at the lock survives the process being killed`() {
        val first = launch(tap())
        awaitText("ThreatWatch is locked")
        val saved = Bundle()
        first.saveInstanceState(saved).pause().stop().destroy()
        launched.clear()
        // A new process has an empty bus.
        first.get().alertLinks.consume(alert)

        val restored = Robolectric.buildActivity(MainActivity::class.java).create(saved).get()

        assertEquals(alert, restored.alertLinks.target.value)
    }

    @Test
    fun `without a screen lock the app opens rather than shutting its owner out`() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(false)
        launch()
        awaitText("Watches")
        assertGone("ThreatWatch is locked")
    }

    @Test
    fun `with the lock off nothing stands in front of the app`() {
        runBlocking { settings.setAppLock(false) }
        launch()
        awaitText("Watches")
        assertGone("ThreatWatch is locked")
    }

    @Test
    fun `the app opens on the chosen start screen`() {
        runBlocking {
            settings.setAppLock(false)
            settings.setStartScreen("Subscriptions")
        }
        launch()
        awaitText("Watches")
        rule.onNode(hasText("Watches") and isSelectable()).assertIsSelected()
    }

    @Test
    fun `choices made on the settings page are saved, and the lock waits for proof`() {
        runBlocking { settings.setAppLock(false) }
        val activity = launch()
        awaitText("Watches")
        passSplash()
        fun saved() = runBlocking { settings.prefs.first() }

        // Saving resumes on the main thread, which only runs when the looper is idled.
        fun awaitSaved(done: (AppPrefs) -> Boolean) =
            rule.waitUntil(TIMEOUT) {
                shadowOf(Looper.getMainLooper()).idle()
                done(saved())
            }

        rule.onNodeWithContentDescription("Settings").performClick()
        awaitText("Appearance")
        click("Light")
        click("Compact")
        click("Reduced")
        click("Wallpaper colours")
        click("Appearance")
        click("Start screen")
        click("Watches")
        click("Start screen")
        click("Security")
        click("App lock")

        awaitSaved { it.themeMode == "Light" && it.compactCards && it.reduceMotion && it.wallpaperColors && it.startScreen == "Subscriptions" }
        assertFalse(saved().appLock, "not before the user has proved who they are")

        rule.runOnUiThread { ViewModelProvider(activity.get())[ShellViewModel::class.java].onAuthSucceeded() }
        awaitSaved { it.appLock }
        assertGone("ThreatWatch is locked")

        click("5 minutes")
        awaitSaved { it.lockAfterSeconds == 300 }
        click("Security")
        click("Privacy and permissions")
        click("Open privacy and permissions")
        awaitText("Use the internet")
        rule.onNodeWithContentDescription("Back").performClick()
        click("About")
        click("Open source licences")
        awaitText("Apache License 2.0")
    }

    /** The cold start sketch covers the app and takes the first tap, so tests that tap let it finish. */
    private fun passSplash() {
        rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
        rule.waitForIdle()
    }

    @Test
    fun `a shortcut tapped while Settings is open leaves Settings behind`() {
        runBlocking { settings.setAppLock(false) }
        val activity = launch()
        awaitText("Watches")
        passSplash()
        rule.onNodeWithContentDescription("Settings").performClick()
        awaitText("Appearance")

        activity.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/subscriptions")))

        rule.waitUntil(TIMEOUT) { rule.onAllNodesWithText("Appearance").fetchSemanticsNodes().isEmpty() }
        rule.onNode(hasText("Watches") and isSelectable()).assertIsSelected()
    }

    @Test
    fun `the Search shortcut on a first start waits for the intro`() {
        runBlocking {
            settings.setAppLock(false)
            settings.setOnboardingSeen(false)
        }
        launch(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/search")).setClass(app, MainActivity::class.java))
        awaitText("Watches")
        passSplash()

        rule.onNodeWithTag("command-field").assertDoesNotExist()
    }

    @Test
    fun `a sheet left open when a tapped alert takes over does not come back`() {
        runBlocking { settings.setAppLock(false) }
        val activity = launch()
        awaitText("Watches")
        passSplash()
        rule.onNodeWithTag("ask-bar").performClick()
        rule.onNodeWithTag("command-field").assertExists()

        activity.newIntent(tap())
        awaitText("Open watch") // only the alerts screen offers it
        rule.runOnUiThread { activity.get().onBackPressedDispatcher.onBackPressed() }
        awaitText("Now")
        rule.waitForIdle()

        rule.onNodeWithTag("command-field").assertDoesNotExist()
    }

    @Test
    fun `the settings page offers the Quick Settings tile with the alert settings`() {
        runBlocking { settings.setAppLock(false) }
        launch()
        awaitText("Watches")
        passSplash()
        rule.onNodeWithContentDescription("Settings").performClick()
        click("Notifications")
        awaitText("Add Quick Settings tile")
    }

    private fun click(text: String) {
        awaitText(text)
        rule.onNodeWithText(text).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val SPLASH_OVER_MS = 4_000L
    }
}
