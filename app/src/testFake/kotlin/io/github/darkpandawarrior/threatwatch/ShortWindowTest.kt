package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A phone on its side. The sections move to a rail so that the stories keep the height. The window here is 832 by
 * 360, a phone's 384 less its status bar, which the test device does not draw.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w832dp-h360dp-land-mdpi")
class ShortWindowTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private var activity: ActivityController<MainActivity>? = null

    @Before
    fun setUp() {
        // Still sketches, so the test clock can go idle.
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen("Feed")
            }
        }
    }

    @After
    fun close() {
        shadowOf(Looper.getMainLooper()).idle()
        activity?.close()
    }

    @Test
    fun `sideways the sections are on a rail and a whole story shows`() {
        launch()
        assertOnRail()
        assertWholeStory()
    }

    @Test
    fun `sideways with large text a whole story still shows`() {
        RuntimeEnvironment.setFontScale(1.3f)
        launch()
        assertOnRail()
        assertWholeStory()
    }

    @Test
    fun `the rail moves between the sections`() {
        launch()
        val radar = hasText("Radar") and isSelectable() and hasAnyAncestor(hasTestTag("nav-rail"))
        rule.onNode(radar).performClick()
        rule.waitForIdle()
        rule.onNode(radar).assertIsSelected()
    }

    @Test
    @Config(qualifiers = "w393dp-h852dp-port-mdpi")
    fun `upright the sections stay at the bottom`() {
        launch()
        assertEquals(1, count(hasTestTag("nav-bar")))
        assertEquals(0, count(hasTestTag("nav-rail")))
    }

    private fun launch() {
        activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        await(hasText("Subscriptions"))
        // The cold start sketch covers the app.
        rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
        // The section chips take their height too, so both must be in before the room is judged.
        await(hasText("All") and isSelectable())
        await(hasTestTag("feed-story"))
        rule.waitForIdle()
    }

    private fun assertOnRail() {
        assertEquals(1, count(hasTestTag("nav-rail")))
        assertEquals(0, count(hasTestTag("nav-bar")))
    }

    private fun assertWholeStory() {
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val stories = rule.onAllNodes(hasTestTag("feed-story")).fetchSemanticsNodes()
        assertTrue(
            stories.any { it.boundsInRoot.height >= it.size.height && it.boundsInRoot.bottom <= screen.bottom },
            "no whole story in $screen: ${stories.map { "${it.boundsInRoot} of height ${it.size.height}" }}",
        )
    }

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun await(matcher: SemanticsMatcher) =
        rule.waitUntil("${matcher.description} on screen", TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            count(matcher) > 0
        }

    private companion object {
        const val TIMEOUT = 20_000L
        const val SPLASH_OVER_MS = 4_000L
    }
}
