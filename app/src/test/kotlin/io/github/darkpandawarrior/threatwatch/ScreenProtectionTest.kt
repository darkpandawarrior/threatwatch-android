package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.darkpandawarrior.threatwatch.core.security.SecureWindow
import io.github.darkpandawarrior.threatwatch.lock.HideFromRecents
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Records what Android 13 and later are told about the Recents thumbnail; nothing can read it back. */
internal class RecentsActivity : ComponentActivity() {
    var recentsScreenshot: Boolean? = null

    override fun setRecentsScreenshotEnabled(enabled: Boolean) {
        recentsScreenshot = enabled
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ScreenProtectionTest {
    @get:Rule val rule = createEmptyComposeRule()

    private var lockOn by mutableStateOf(false)
    private var restrictedStory by mutableStateOf(false)

    private fun show(): RecentsActivity {
        val activity = Robolectric.buildActivity(RecentsActivity::class.java).setup().get()
        activity.setContent {
            SecureWindow(enabled = restrictedStory)
            HideFromRecents(lockOn)
        }
        rule.waitForIdle()
        return activity
    }

    private fun change(block: () -> Unit) {
        rule.runOnUiThread(block)
        rule.waitForIdle()
    }

    private val RecentsActivity.secure get() = window.attributes.flags and FLAG_SECURE != 0

    @Test
    fun `from Android 13 the lock hides the thumbnail and leaves screenshots alone`() {
        val activity = show()
        change { lockOn = true }
        assertEquals(false, activity.recentsScreenshot)
        assertFalse(activity.secure)
        change { lockOn = false }
        assertEquals(true, activity.recentsScreenshot)
    }

    @Test
    @Config(sdk = [30])
    fun `before Android 13 the window is secure while the lock is on`() {
        val activity = show()
        change { lockOn = true }
        assertTrue(activity.secure)
        change { lockOn = false }
        assertFalse(activity.secure)
    }

    @Test
    @Config(sdk = [30])
    fun `the flag stays for whichever of the lock and a restricted story still needs it`() {
        val activity = show()
        // The story first, then the lock over it: the order that restoring the previous value gets wrong.
        change { restrictedStory = true }
        change { lockOn = true }
        change { restrictedStory = false }
        assertTrue(activity.secure, "the lock still needs it")

        change { restrictedStory = true }
        change { lockOn = false }
        assertTrue(activity.secure, "the story still needs it")
        change { restrictedStory = false }
        assertFalse(activity.secure)
    }
}
