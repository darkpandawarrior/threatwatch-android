package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.di.DebugMenuModule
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

/**
 * Which builds offer the debug menu. A fake build talks to a server inside the app, so it has the menu in debug
 * and in release. A live release talks to a real server and leaves them out. The unit tests
 * of each variant run this against that variant's build.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugMenuTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val launched = mutableListOf<ActivityController<MainActivity>>()
    private val variant = BuildConfig.FLAVOR + BuildConfig.BUILD_TYPE.replaceFirstChar(Char::uppercase)
    private val hasMenu =
        mapOf("fakeDebug" to true, "fakeRelease" to true, "liveDebug" to true, "liveRelease" to false).getValue(variant)

    @Before
    fun setUp() {
        // Still sketches, so the test clock can go idle.
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val settings = AppSettings(app)
        runBlocking {
            settings.setOnboardingSeen(true)
            settings.setAppLock(false)
            settings.setStartScreen("Feed")
        }
    }

    @After
    fun close() {
        shadowOf(Looper.getMainLooper()).idle()
        launched.forEach { it.close() }
    }

    @Test
    fun `every fake build has the menu and of the live builds only debug has it`() {
        assertEquals(hasMenu, BuildConfig.DEBUG_MENU, variant)
    }

    @Test
    fun `the request log keeps headers and bodies exactly where there is a menu to read them`() {
        assertEquals(hasMenu, DebugMenuModule.requestLog().keepDetail, variant)
    }

    @Test
    fun `the debug section is listed only when the build has the menu`() {
        assertEquals(4, sectionsFor(debugMenu = true).size)
        assertEquals(1, sectionsFor(debugMenu = true).count { it.route == DebugRoute })
        assertEquals(3, sectionsFor(debugMenu = false).size)
        assertEquals(0, sectionsFor(debugMenu = false).count { it.route == DebugRoute })
    }

    @Test
    fun `the running app shows the debug tab as its build says and the tab opens the menu`() {
        launched += Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java)).setup()
        rule.waitUntil(TIMEOUT) { rule.onAllNodesWithText("Watches").fetchSemanticsNodes().isNotEmpty() }
        val tab = hasText("Lab") and isSelectable()

        assertEquals(if (hasMenu) 1 else 0, rule.onAllNodes(tab).fetchSemanticsNodes().size, variant)

        if (hasMenu) {
            // The action, not a touch: the start-up splash may still be over the bar and would take the touch.
            rule.onNode(tab).performSemanticsAction(SemanticsActions.OnClick)
            rule.waitUntil(TIMEOUT) { rule.onAllNodes(hasText("Lab") and isHeading()).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    private companion object {
        const val TIMEOUT = 30_000L
    }
}
