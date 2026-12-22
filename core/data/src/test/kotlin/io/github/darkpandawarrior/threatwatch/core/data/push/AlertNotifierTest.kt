package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertNotifierTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val sub = "8127922c-a1f5-47c1-ac3e-9886058a9dce"

    private fun content(window: String, count: Int = 3) =
        PushContent(AlertTarget(sub, window), "Ransomware", "Three new stories matched", count)

    private fun notifier() =
        AlertNotifier(context).apply {
            launchIntent = { Intent(Intent.ACTION_MAIN).setClassName(context.packageName, "x.Main") }
        }

    @Test
    fun `every channel the app declares is one it posts to`() {
        assertEquals(listOf(ThreatWatchChannels.ALERTS), NotificationChannelManager.specs(context).map { it.id })
    }

    @Test
    fun `two windows get two notifications with two different pending intents`() {
        shadowOf(context).grantPermissions("android.permission.POST_NOTIFICATIONS")
        val n = notifier()
        val w1 = "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"
        val w2 = "1e7c6d1f-ae68-4d9b-8e6b-7a4b8b4a3c21"
        assertTrue(n.post(content(w1)))
        assertTrue(n.post(content(w2)))
        val posted = shadowOf(nm).allNotifications
        assertEquals(2, posted.size)
        val intents = posted.map { shadowOf(it.contentIntent).savedIntent.dataString }
        assertEquals(setOf("threatwatch://alerts/$sub/$w1", "threatwatch://alerts/$sub/$w2"), intents.toSet())
        assertNotEquals(AlertNotifier.idFor(AlertTarget(sub, w1)), AlertNotifier.idFor(AlertTarget(sub, w2)))
    }

    @Test
    fun `the same window replaces its own notification instead of stacking`() {
        shadowOf(context).grantPermissions("android.permission.POST_NOTIFICATIONS")
        val n = notifier()
        val w = "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"
        n.post(content(w, 1))
        n.post(content(w, 2))
        assertEquals(1, shadowOf(nm).allNotifications.size)
    }

    @Test
    fun `the notification is immutable, auto-cancels and hides its text on the lock screen`() {
        shadowOf(context).grantPermissions("android.permission.POST_NOTIFICATIONS")
        notifier().post(content("0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"))
        val n = shadowOf(nm).allNotifications.single()
        assertTrue(shadowOf(n.contentIntent).isActivity)
        assertTrue(shadowOf(n.contentIntent).flags and android.app.PendingIntent.FLAG_IMMUTABLE != 0)
        assertTrue(n.flags and android.app.Notification.FLAG_AUTO_CANCEL != 0)
        assertNotNull(n.publicVersion)
        assertEquals(ThreatWatchChannels.ALERTS, n.channelId)
        assertEquals("Ransomware", n.extras.getString(android.app.Notification.EXTRA_TITLE))
    }

    @Test
    fun `nothing is posted without the notification permission`() {
        shadowOf(context).denyPermissions("android.permission.POST_NOTIFICATIONS")
        assertEquals(false, notifier().post(content("0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10")))
        assertEquals(0, shadowOf(nm).allNotifications.size)
    }
}
