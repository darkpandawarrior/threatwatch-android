package io.github.darkpandawarrior.threatwatch

import android.os.Looper
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.assertTrue

/** Two tests in order: the first ends with work queued, the second needs the dispatcher that work was on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DrainFramesTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @Test
    fun aTestEndsWithFrameWorkQueued() {
        CoroutineScope(AndroidUiDispatcher.Main).launch {}
    }

    @Test
    fun theNextTestStillGetsFrames() {
        var ran = false
        CoroutineScope(AndroidUiDispatcher.Main).launch { ran = true }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        assertTrue(ran, "Compose's main dispatcher is stalled by the test before")
    }
}
