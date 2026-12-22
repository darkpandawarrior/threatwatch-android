package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.rememberHeartbeat
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A scene redraws when its time changes, so these count the changes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class SketchClockTest {
    @get:Rule val rule = createComposeRule()

    private var focused by mutableStateOf(true)
    private val window =
        object : WindowInfo {
            override val isWindowFocused: Boolean get() = focused
        }

    private fun clock(): SketchClock {
        var clock: SketchClock? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TestTheme(reduced = false) {
                CompositionLocalProvider(LocalWindowInfo provides window) { clock = rememberSketchClock() }
            }
        }
        rule.mainClock.advanceTimeByFrame()
        return assertNotNull(clock)
    }

    /** Writes state the way the platform would: on the main thread, told to Compose at once, then given time to act. */
    private fun change(write: () -> Unit) {
        rule.runOnUiThread {
            write()
            Snapshot.sendApplyNotifications()
        }
        rule.mainClock.advanceTimeBy(200)
    }

    /** How many frames out of one second's worth saw a new value. */
    private fun changesInASecond(read: () -> Any): Int {
        var last = read()
        var changes = 0
        repeat(62) {
            rule.mainClock.advanceTimeByFrame()
            val now = read()
            if (now != last) changes++
            last = now
        }
        return changes
    }

    @Test
    fun aSceneRedrawsBetweenTwelveAndTwentyFourTimesASecond() {
        val clock = clock()
        val changes = changesInASecond { clock.timeMs }
        assertTrue(changes in 12..24, "$changes updates in a second")
    }

    @Test
    fun aSceneHoldsItsPoseAfterFifteenSeconds() {
        val clock = clock()
        rule.mainClock.advanceTimeBy(16_000)
        assertTrue(clock.timeMs in 14_000L..15_100L, "stopped at ${clock.timeMs}")
        assertEquals(0, changesInASecond { clock.timeMs })
    }

    /** A sheet or a dialog is a window of its own and takes the focus from the one under it. */
    @Test
    fun aSceneUnderASheetStands() {
        val clock = clock()
        change { focused = false }
        assertEquals(0, changesInASecond { clock.timeMs })

        change { focused = true }
        assertTrue(changesInASecond { clock.timeMs } > 0, "and carries on when the sheet closes")
    }

    @Test
    fun aSceneOutOfSightStands() {
        var away by mutableStateOf(false)
        var drawn = -1L
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TestTheme(reduced = false) {
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    Box {
                        SketchStage(Modifier.offset(y = if (away) 2_000.dp else 0.dp).size(100.dp), 100f, 100f, null) { drawn = it.timeMs }
                    }
                }
            }
        }
        fun drawnAt(): Long {
            rule.onRoot().captureToImage()
            return drawn
        }
        rule.mainClock.advanceTimeBy(1_000)
        change { away = true }
        rule.mainClock.advanceTimeBy(5_000)
        change { away = false }
        val back = drawnAt()
        assertTrue(back in 500L..1_900L, "drew at $back after about a second of play")

        rule.mainClock.advanceTimeBy(1_000)
        assertTrue(drawnAt() > back, "and carries on once it is back")
    }

    @Test
    fun theHeartbeatIsAsSlowAndRestsWithNoRing() {
        var beat: State<Float>? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TestTheme(reduced = false) {
                CompositionLocalProvider(LocalWindowInfo provides window) { beat = rememberHeartbeat() }
            }
        }
        rule.mainClock.advanceTimeByFrame()
        val read = assertNotNull(beat)
        val changes = changesInASecond { read.value }
        assertTrue(changes in 12..24, "$changes updates in a second")

        rule.mainClock.advanceTimeBy(16_000)
        assertEquals(0f, read.value)
        assertEquals(0, changesInASecond { read.value })
    }
}
