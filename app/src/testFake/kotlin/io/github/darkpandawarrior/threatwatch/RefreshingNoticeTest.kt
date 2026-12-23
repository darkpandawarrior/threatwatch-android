package io.github.darkpandawarrior.threatwatch

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

/**
 * "Refreshing your session" makes room for itself. In every frame while it comes and goes, it does not lie over the
 * title of the screen under it, and neither the title nor the side rail goes up under the status bar. Nor does either
 * leave room for the status bar a second time under the notice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RefreshingNoticeTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    @Config(qualifiers = "w393dp-h852dp-mdpi")
    fun `upright, every frame keeps the title clear`() = everyFrame(rail = false, motion = true)

    @Test
    @Config(qualifiers = "w852dp-h393dp-land-mdpi")
    fun `sideways, every frame keeps the rail and the title clear`() = everyFrame(rail = true, motion = true)

    @Test
    @Config(qualifiers = "w852dp-h393dp-land-mdpi")
    fun `with animations off, every frame keeps the rail and the title clear`() = everyFrame(rail = true, motion = false)

    private fun everyFrame(
        rail: Boolean,
        motion: Boolean,
    ) {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, if (motion) 1f else 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen("Feed")
            }
        }
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            // Robolectric has no status bar of its own. At mdpi a pixel is a dp.
            ViewCompat.dispatchApplyWindowInsets(
                activity.get().window.decorView,
                WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS_BAR, 0, 0))
                    .build(),
            )
            val sections = hasTestTag("nav-bar") or hasTestTag("nav-rail")
            val tab = hasText("Map") and isSelectable() and hasAnyAncestor(sections)
            await(tab)
            rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
            rule.mainClock.autoAdvance = false
            EntryPointAccessors.fromApplication(app, ScaleEntryPoint::class.java).backend().expireTokenNow()
            rule.onNode(tab).performClick()

            val notice = hasText("Refreshing your session")
            val title = hasText("Threat map") and isHeading()
            var shown = false
            var after = 0
            var frame = 0
            while (after < FRAMES_AFTER && frame++ < FRAMES) {
                rule.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                Thread.sleep(16) // the fake backend takes a second of real time to refresh

                val there = exists(notice)
                if (there) shown = true else if (shown) after++
                if (!exists(title)) continue
                val heading = rule.onNode(title).getUnclippedBoundsInRoot()
                assertTrue(heading.top >= STATUS_BAR.dp, "frame $frame: the title is under the status bar at ${heading.top}")
                val item = if (rail) rule.onNode(hasText("Now") and isSelectable() and hasAnyAncestor(sections)).getUnclippedBoundsInRoot() else null
                if (item != null) {
                    assertTrue(item.top >= STATUS_BAR.dp, "frame $frame: the rail is under the status bar at ${item.top}")
                }
                if (there) {
                    val pill = rule.onNode(notice, useUnmergedTree = true).getUnclippedBoundsInRoot()
                    assertTrue(pill.bottom <= heading.top, "frame $frame: the notice ($pill) lies on the title ($heading)")
                    // A gap as tall as the status bar means something under the notice padded for it again.
                    val titleGap = heading.top - pill.bottom
                    assertTrue(titleGap < STATUS_BAR.dp, "frame $frame: $titleGap between the notice and the title")
                    if (item != null) {
                        val railGap = item.top - pill.bottom
                        assertTrue(railGap < STATUS_BAR.dp, "frame $frame: $railGap between the notice and the rail")
                    }
                }
            }
            assertTrue(shown, "the notice never appeared")
            assertTrue(after >= FRAMES_AFTER, "the notice never left")
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
            activity.close()
        }
    }

    private fun exists(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun await(matcher: SemanticsMatcher) {
        repeat(TRIES) {
            if (exists(matcher)) return
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            Thread.sleep(10)
        }
        error("never appeared: ${matcher.description}")
    }

    private companion object {
        const val STATUS_BAR = 40
        const val TRIES = 600
        const val FRAMES = 600
        const val FRAMES_AFTER = 40
        const val SPLASH_OVER_MS = 2_000L
    }
}
