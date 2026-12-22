package io.github.darkpandawarrior.threatwatch

import android.content.Intent
import android.net.Uri
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** API 30, where Back finishes the activity, so reopening from Recents replays the intent that first started it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class MainActivityLaunchTest {
    private val sub = "8127922c-a1f5-47c1-ac3e-9886058a9dce"
    private val window = "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"

    private fun tap(flags: Int = 0): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://alerts/$sub/$window"))
            .setClass(RuntimeEnvironment.getApplication(), MainActivity::class.java)
            .addFlags(flags)

    private fun pendingAlert(intent: Intent): AlertTarget? =
        Robolectric.buildActivity(MainActivity::class.java, intent).create().get().alertLinks.target.value

    @Test
    fun `a notification tap publishes its alert`() {
        assertEquals(AlertTarget(sub, window), pendingAlert(tap()))
    }

    @Test
    fun `reopening from Recents does not open the old alert again`() {
        assertNull(pendingAlert(tap(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
    }
}
