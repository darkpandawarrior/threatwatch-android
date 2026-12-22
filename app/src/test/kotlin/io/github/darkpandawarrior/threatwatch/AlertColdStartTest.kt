package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A tapped alert starts the app: the alert is the first screen there is, frame by frame. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertColdStartTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val alert = AlertTarget("8127922c-a1f5-47c1-ac3e-9886058a9dce", "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10")

    @Test
    fun `no frame shows the feed or its bar before the alert`() {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen("Feed")
            }
        }
        rule.mainClock.autoAdvance = false
        val tap = Intent(Intent.ACTION_VIEW, Uri.parse(AlertLinks.uri(alert).toString())).setClass(app, MainActivity::class.java)
        val activity = Robolectric.buildActivity(MainActivity::class.java, tap).setup()
        try {
            var opened = false
            var frames = 0
            while (!opened && frames++ < FRAMES) {
                for (text in listOf("Threat feed", "Radar")) {
                    assertEquals(0, rule.onAllNodesWithText(text).fetchSemanticsNodes().size, "\"$text\" at frame $frames")
                }
                // Only the alerts screen offers it.
                opened = rule.onAllNodesWithText("Open subscription").fetchSemanticsNodes().isNotEmpty()
                rule.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                Thread.sleep(5) // the settings and the fake backend answer on their own threads
            }
            assertTrue(opened, "the alert never opened")
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
            activity.close()
        }
    }

    private companion object {
        const val FRAMES = 1_500
    }
}
