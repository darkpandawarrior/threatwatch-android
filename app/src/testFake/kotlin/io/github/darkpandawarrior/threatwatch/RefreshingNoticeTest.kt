package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import dagger.hilt.android.EntryPointAccessors
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.scale.ScaleEntryPoint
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
import kotlin.test.assertTrue

/** "Refreshing your session" makes room for itself: it never lies over the title of the screen under it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class RefreshingNoticeTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `the notice sits above the screen, not on its title`() {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen("Feed")
            }
        }
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val tab = hasText("Radar") and isSelectable()
            await(tab)
            rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
            EntryPointAccessors.fromApplication(app, ScaleEntryPoint::class.java).backend().expireTokenNow()
            rule.onNode(tab).performClick()

            val notice = hasText("Refreshing your session")
            await(notice)
            val pill = rule.onNode(notice, useUnmergedTree = true).getUnclippedBoundsInRoot()
            val title = rule.onNode(hasText("Radar") and isHeading()).getUnclippedBoundsInRoot()
            assertTrue(pill.bottom <= title.top, "the notice ($pill) lies on the title ($title)")
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
            activity.close()
        }
    }

    private fun await(matcher: androidx.compose.ui.test.SemanticsMatcher) {
        repeat(TRIES) {
            if (rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            Thread.sleep(10)
        }
        error("never appeared: ${matcher.description}")
    }

    private companion object {
        const val TRIES = 600
        const val SPLASH_OVER_MS = 2_000L
    }
}
