package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A tapped alert starts the app: the alert is the first screen there is, frame by frame, to a screen reader and to
 * the eye. No Compose test rule here: the activity holds its splash by cancelling draws, and with native graphics
 * the rule's idling then never ends. Frames come one at a time from the looper's clock.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A phone's size: with real text metrics the default window has no room left for the alert's list.
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class AlertColdStartTest {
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
        val tap = Intent(Intent.ACTION_VIEW, Uri.parse(AlertLinks.uri(alert).toString())).setClass(app, MainActivity::class.java)
        ShadowChoreographer.setPaused(true)
        val activity = Robolectric.buildActivity(MainActivity::class.java, tap).setup()
        try {
            val window = activity.get().window.decorView
            var opened = false
            var frames = 0
            while (!opened && frames++ < FRAMES) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                Thread.sleep(5) // the settings and the fake backend answer on their own threads
                // Drawn every frame, as on a phone: drawing also lays out what changed.
                val colours = window.coloursInTheMiddle()

                val said = window.said()
                for (text in listOf("Threat feed", "Radar")) {
                    assertTrue(text !in said, "\"$text\" at frame $frames")
                }
                // Semantics cannot see paint. Until the alert screen is up, the middle of the window is one flat colour.
                // The session notice above it and the permission banner below it may draw.
                if ("Back" !in said) {
                    assertEquals(1, colours, "something was drawn before the alert, at frame $frames")
                }
                // Only the alerts screen offers it.
                opened = "Open subscription" in said
            }
            assertTrue(opened, "the alert never opened")
            assertTrue(window.coloursInTheMiddle() > 1, "the drawn check sees nothing even with the alert up")
        } finally {
            activity.close()
        }
    }

    /** Every text and description a screen reader gets now. */
    private fun View.said(): List<String> =
        composeRoot()?.semanticsOwner?.getAllSemanticsNodes(mergingEnabled = true).orEmpty().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }

    private fun View.composeRoot(): RootForTest? =
        this as? RootForTest
            ?: (this as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { group.getChildAt(it).composeRoot() } }

    private fun View.coloursInTheMiddle(): Int {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(picture))
        val top = height / 4
        val rows = height * 3 / 5 - top
        val pixels = IntArray(width * rows)
        picture.getPixels(pixels, 0, width, 0, top, width, rows)
        picture.recycle()
        return pixels.distinct().size
    }

    private companion object {
        const val FRAMES = 1_500
    }
}
