package io.github.darkpandawarrior.threatwatch.feature.insights

import android.graphics.RuntimeShader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.domain.map.WorldAtlas
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.feature.insights.map.Camera
import io.github.darkpandawarrior.threatwatch.feature.insights.map.MapFrame
import io.github.darkpandawarrior.threatwatch.feature.insights.map.SCAN_SHADER
import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The map with motion on, in a window that has the focus: what the still pictures never run. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class ThreatMapMotionTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("Asia/Kolkata")
    private val focused =
        object : WindowInfo {
            override val isWindowFocused = true
        }

    @Composable
    private fun Moving(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalReducedMotion provides false, LocalWindowInfo provides focused, content = content)

    private fun show(state: () -> RadarState = { mapState() }) {
        rule.mainClock.autoAdvance = false
        rule.setScreen { Moving { RadarHome(state(), zone, RadarActions()) } }
        rule.mainClock.advanceTimeByFrame()
    }

    private fun mapPixels() = rule.onNodeWithTag("world-map").captureToImage().toPixelMap().buffer.toList()

    @Test
    fun theShaderCompiles() {
        RuntimeShader(SCAN_SHADER)
    }

    @Test
    fun theLightMovesOverTheMap() {
        show()
        rule.mainClock.advanceTimeBy(2_000)
        val first = mapPixels()
        rule.mainClock.advanceTimeBy(2_000)
        assertFalse(first == mapPixels())
    }

    @Test
    @Config(sdk = [31])
    fun below13TheGradientMovesToo() {
        // The app's manifest merge declares this; a library's test APK does not.
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        show()
        rule.mainClock.advanceTimeBy(2_000)
        val first = mapPixels()
        rule.mainClock.advanceTimeBy(2_000)
        assertFalse(first == mapPixels())
    }

    @Test
    fun aNewStoryRipplesAndTheReplayRuns() {
        val state = mutableStateOf(mapState(mapStories().drop(9)))
        show { state.value }
        rule.mainClock.advanceTimeBy(3_000)
        state.value = mapState(mapStories())
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Replay").performClick()
        rule.mainClock.advanceTimeBy(5_000)
        rule.onNodeWithText("Pause").assertExists()
        rule.mainClock.advanceTimeBy(12_000)
        rule.onNodeWithText("Replay").assertExists()
    }

    @Test
    fun aTapOnTheMapOpensThatCountry() {
        rule.setScreen { RadarHome(mapState(), zone, RadarActions()) }
        rule.onNodeWithTag("world-map").performTouchInput {
            val frame = MapFrame(Size(width.toFloat(), height.toFloat()), Camera.WORLD)
            val brazil = frame.toScreen(WorldAtlas.project(-52f, -10f))
            click(Offset(brazil.x, brazil.y))
        }
        rule.waitForIdle()
        rule.onNodeWithText("3 stories in the last 7 days name it as a target.").assertExists()
    }
}
