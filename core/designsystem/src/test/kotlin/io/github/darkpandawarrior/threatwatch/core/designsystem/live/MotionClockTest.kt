@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)

package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import android.content.Intent
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The one clock behind every moving part: its rate, when it rests and when it stands. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class MotionClockTest {
    @get:Rule val rule = createComposeRule()

    private val clock = MotionClock()
    private var focused by mutableStateOf(true)
    private var reduced by mutableStateOf(false)
    private var showing by mutableStateOf(true)
    private var revision by mutableIntStateOf(0)
    private val window =
        object : WindowInfo {
            override val isWindowFocused: Boolean get() = focused
        }
    private val owner =
        object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
            override val lifecycle: Lifecycle get() = registry
        }

    private fun show() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TestTheme(reduced = reduced) {
                CompositionLocalProvider(LocalWindowInfo provides window, LocalLifecycleOwner provides owner) {
                    ProvideMotionClock(clock) {
                        WakeMotion(revision)
                        if (showing) {
                            val motion = rememberMotionClock()
                            Canvas(Modifier.size(100.dp).testTag("part")) { motion.frame }
                        } else {
                            Box(Modifier.size(100.dp))
                        }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeByFrame()
    }

    private fun change(write: () -> Unit) {
        rule.runOnUiThread {
            write()
            Snapshot.sendApplyNotifications()
        }
        rule.mainClock.advanceTimeBy(100)
    }

    /** Ticks in ten seconds, as a rate per second. */
    private fun ticksPerSecond(): Double {
        val before = clock.frame
        rule.mainClock.advanceTimeBy(10_000)
        return (clock.frame - before) / 10.0
    }

    @Test
    fun `moving parts get at most thirty frames a second`() {
        show()
        val rate = ticksPerSecond()
        assertTrue(rate in 24.0..30.0, "$rate a second")
    }

    @Test
    fun `after a minute without a touch it ticks once a second and a touch wakes it`() {
        show()
        rule.mainClock.advanceTimeBy(61_000)
        assertTrue(clock.resting)
        val slow = ticksPerSecond()
        assertTrue(slow in 0.8..1.1, "$slow a second")

        rule.onNodeWithTag("part").performTouchInput { click() }
        rule.mainClock.advanceTimeBy(100)

        assertFalse(clock.resting)
        assertTrue(ticksPerSecond() > 20)
    }

    /** Ticks while [seconds] pass. */
    private fun ticksOver(seconds: Int): Long {
        val before = clock.frame
        rule.mainClock.advanceTimeBy(seconds * 1_000L)
        return clock.frame - before
    }

    @Test
    fun `a new story moves things for a few seconds and then it rests again`() {
        show()
        rule.mainClock.advanceTimeBy(61_000)
        change { revision++ }
        assertTrue(ticksOver(5) > 120, "it moves for the ping and the lantern")
        rule.mainClock.advanceTimeBy(1_500)
        assertTrue(clock.resting)
        assertTrue(ticksPerSecond() in 0.8..1.1)
    }

    @Test
    fun `with a story every 45 seconds and no touch it still rests`() {
        show()
        rule.mainClock.advanceTimeBy(61_000)
        var ticks = 0L
        repeat(6) {
            ticks += ticksOver(45)
            change { revision++ }
        }
        ticks += ticksOver(30)
        // Five minutes: six stories at 6 s of 30 a second, and once a second otherwise. It was about 8,800.
        assertTrue(ticks < 1_600, "$ticks frames in five minutes")
    }

    @Test
    fun `a story does not cut short the minute a touch gives`() {
        show()
        rule.mainClock.advanceTimeBy(61_000)
        rule.onNodeWithTag("part").performTouchInput { click() }
        rule.mainClock.advanceTimeBy(1_000)
        change { revision++ }
        rule.mainClock.advanceTimeBy(20_000)
        assertFalse(clock.resting)
        assertTrue(ticksPerSecond() > 20)
    }

    @Test
    fun `new data wakes it`() {
        show()
        rule.mainClock.advanceTimeBy(61_000)
        change { clock.wake() }
        assertTrue(ticksPerSecond() > 20)
    }

    @Test
    fun `it stops when the screen is not visible and carries on when it is`() {
        show()
        change { owner.registry.currentState = Lifecycle.State.CREATED }
        assertEquals(0.0, ticksPerSecond())
        change { owner.registry.currentState = Lifecycle.State.RESUMED }
        assertTrue(ticksPerSecond() > 20)
    }

    @Test
    fun `it stops when nothing on screen reads it`() {
        show()
        change { showing = false }
        assertEquals(0.0, ticksPerSecond())
    }

    private fun stands() {
        val played = clock.playMs
        val rate = ticksPerSecond()
        assertTrue(rate in 0.8..1.1, "numbers still update, $rate a second")
        assertEquals(played, clock.playMs, "nothing moves")
    }

    @Test
    fun `under reduced motion nothing moves but numbers still update`() {
        reduced = true
        show()
        rule.mainClock.advanceTimeBy(100)
        stands()
    }

    @Test
    fun `under battery saver nothing moves`() {
        show()
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        rule.runOnUiThread {
            shadowOf(context.getSystemService(PowerManager::class.java)).setIsPowerSaveMode(true)
            context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_500)
        stands()
    }

    @Test
    fun `under a sheet or a dialog nothing moves`() {
        show()
        change { focused = false }
        stands()
    }

    @Test
    fun `a second of ticks recomposes nothing around the watch dial`() {
        val start = Instant.parse("2026-12-22T12:00:00Z")
        var now = start
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TestTheme(reduced = false) {
                ProvideMotionClock(clock) {
                    WatchDial(
                        dots = listOf(DialDot("a", start.minusSeconds(60), androidx.compose.ui.graphics.Color.Red)),
                        now = { now },
                        zone = ZoneOffset.UTC,
                        description = "dial",
                        nextAlertAt = start.plusSeconds(3_600),
                        // With the hand on, which must not read the clock either.
                        onPick = {},
                        modifier = Modifier.size(220.dp),
                    )
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        val ran = mutableListOf<String>()
        Composer.setTracer(
            object : CompositionTracer {
                override fun isTraceInProgress() = true

                override fun traceEventStart(
                    key: Int,
                    dirty1: Int,
                    dirty2: Int,
                    info: String,
                ) {
                    ran += info
                }

                override fun traceEventEnd() = Unit
            },
        )
        val before = clock.frame
        try {
            repeat(10) {
                now = now.plusSeconds(1)
                rule.mainClock.advanceTimeBy(1_000)
            }
        } finally {
            Composer.setTracer(null)
        }
        assertTrue(clock.frame - before > 200, "the clock ran")
        assertEquals(emptyList(), ran.toList())
    }
}
