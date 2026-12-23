package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertNotifierTest {
    @Test
    fun `every channel the app declares is one it posts to`() {
        assertEquals(listOf(ThreatWatchChannels.ALERTS), NotificationChannelManager.specs(context).map { it.id })
    }

    @Test
    fun `two windows get two notifications with two different pending intents`() {
        allowNotifications()
        val n = notifier()
        assertTrue(n.post(content(W1)))
        assertTrue(n.post(content(W2)))
        val posted = alerts()
        assertEquals(2, posted.size)
        val intents = posted.map { shadowOf(it.contentIntent).savedIntent.dataString }
        assertEquals(setOf("threatwatch://alerts/$SUB/$W1", "threatwatch://alerts/$SUB/$W2"), intents.toSet())
        assertNotEquals(AlertNotifier.idFor(AlertTarget(SUB, W1)), AlertNotifier.idFor(AlertTarget(SUB, W2)))
    }

    @Test
    fun `the same window replaces its own notification instead of stacking`() {
        allowNotifications()
        val n = notifier()
        n.post(content(count = 1))
        n.post(content(count = 2))
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun `the oldest alert is taken down before Android would drop the newest`() {
        allowNotifications()
        val n = notifier()
        val windows = (1..30).map { "00000000-0000-4000-8000-${it.toString().padStart(12, '0')}" }
        windows.forEach {
            Thread.sleep(2) // the order of arrival is the notification's time
            assertTrue(n.post(content(it)))
        }
        val showing = alerts().map { shadowOf(it.contentIntent).savedIntent.dataString!!.substringAfterLast('/') }
        assertEquals(windows.takeLast(AlertNotifier.MAX_ALERTS).toSet(), showing.toSet())
    }

    @Test
    fun `the notification is immutable, auto-cancels and hides its text on the lock screen`() {
        allowNotifications()
        notifier().post(content())
        val n = shadowOf(notificationManager).allNotifications.single()
        assertTrue(shadowOf(n.contentIntent).isActivity)
        assertTrue(shadowOf(n.contentIntent).flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertTrue(n.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertNotNull(n.publicVersion)
        assertEquals(ThreatWatchChannels.ALERTS, n.channelId)
        assertEquals("Ransomware", n.extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun `nothing is posted without the notification permission`() {
        shadowOf(context).denyPermissions("android.permission.POST_NOTIFICATIONS")
        assertEquals(false, notifier().post(content()))
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun `titles are added to the same alert, with how many more there are`() =
        runTest {
            allowNotifications()
            val api = WindowApi { windowPage(listOf("One", "Two", "Three", "Four", "Five"), count = 7) }
            assertTrue(notifier(api).postThenAddTitles(content(count = 7)))
            val alert = notificationManager.activeNotifications.single()
            assertEquals(AlertNotifier.idFor(content().target), alert.id)
            assertEquals(listOf("One", "Two", "Three", "Four", "Five"), alert.notification.lines())
            val summary = alert.notification.text(Notification.EXTRA_SUMMARY_TEXT).orEmpty()
            assertTrue(summary.startsWith("+2 more \u00b7 Dial shows Ransomware at "), summary)
            assertEquals(7, alert.notification.number)
            assertTrue(alert.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
            assertEquals(listOf<Any?>(SUB, W1, 5, 0), api.asked.single(), "one small request, not the whole window")
        }

    @Test
    fun `the basic alert is out before the titles are asked for`() =
        runTest {
            allowNotifications()
            var showing = 0
            val api = WindowApi()
            api.answer = {
                showing = alerts().size
                windowPage(listOf("One"))
            }
            notifier(api).postThenAddTitles(content())
            assertEquals(1, showing)
        }

    @Test
    fun `a title request that hangs, fails or finds nothing leaves the one basic alert`() =
        runTest {
            allowNotifications()
            val answers: List<suspend () -> WindowMatchesDto> =
                listOf(
                    { awaitCancellation() },
                    { throw IOException("offline") },
                    { throw HttpException(Response.error<Any>(404, "{}".toResponseBody())) },
                    { throw HttpException(Response.error<Any>(503, "{}".toResponseBody())) },
                    { windowPage(emptyList()) },
                )
            for (answer in answers) {
                notificationManager.cancelAll()
                assertTrue(notifier(WindowApi(answer)).postThenAddTitles(content()))
                val alert = alerts().single()
                assertNull(alert.lines())
                assertEquals("Three new stories matched", alert.text(Notification.EXTRA_TEXT))
            }
        }

    @Test
    fun `a title lookup that cannot even be built leaves the alert`() =
        runTest {
            allowNotifications()
            val n =
                AlertNotifier(context, { error("no network stack") }, FlagStore(), { error("nothing to draw") }).apply {
                    launchIntent = { Intent(Intent.ACTION_MAIN).setClassName(context.packageName, "x.Main") }
                }
            assertTrue(n.postThenAddTitles(content()))
            assertEquals(1, alerts().size)
        }

    @Test
    fun `an alert dismissed while the titles load stays dismissed`() =
        runTest {
            allowNotifications()
            val api = WindowApi()
            api.answer = {
                notificationManager.cancel(AlertNotifier.idFor(content().target))
                windowPage(listOf("One"))
            }
            notifier(api).postThenAddTitles(content())
            assertEquals(0, alerts().size)
        }

    @Test
    fun `nothing is posted or asked for once the user has signed out`() {
        allowNotifications()
        val queued = mutableListOf<AlertTarget>()
        val session = FlagStore(signedOut = true)
        val n = notifier(session = session).apply { queueTitles = { queued += it } }

        assertFalse(n.deliver(content()))
        assertFalse(n.post(content()))

        assertEquals(0, notificationManager.activeNotifications.size)
        assertEquals(emptyList(), queued)
    }

    @Test
    fun `a push after signing in again is shown`() =
        runTest {
            allowNotifications()
            val session = FlagStore(signedOut = true)
            val n = notifier(session = session)
            assertFalse(n.post(content()))

            session.setSignedOut(false)

            assertTrue(n.post(content()))
            assertEquals(1, alerts().size)
        }

    @Test
    fun `no titles are asked for when the alert could not be shown`() {
        shadowOf(context).denyPermissions("android.permission.POST_NOTIFICATIONS")
        val queued = mutableListOf<AlertTarget>()
        val n = notifier().apply { queueTitles = { queued += it } }
        assertFalse(n.deliver(content()))
        assertEquals(emptyList(), queued)
    }

    @Test
    fun `deliver posts the basic alert and queues the titles for that window without asking for them`() {
        allowNotifications()
        val api = WindowApi()
        var showingWhenQueued = 0
        val queued = mutableListOf<AlertTarget>()
        val n =
            notifier(api).apply {
                queueTitles = {
                    queued += it
                    showingWhenQueued = alerts().size
                }
            }
        assertTrue(n.deliver(content()))
        assertEquals(listOf(content().target), queued)
        assertEquals(1, showingWhenQueued)
        assertEquals(0, api.asked.size)
    }

    @Test
    fun `titles that cannot be queued still leave the alert`() {
        allowNotifications()
        val n = notifier().apply { queueTitles = { error("no WorkManager") } }
        assertTrue(n.deliver(content()))
        assertEquals(1, alerts().size)
    }

    @Test
    fun `an alert dismissed before the titles step runs is not asked about and stays dismissed`() =
        runTest {
            allowNotifications()
            val api = WindowApi()
            val n = notifier(api)
            n.post(content())
            notificationManager.cancel(AlertNotifier.idFor(content().target))
            n.addTitles(content().target)
            assertEquals(0, api.asked.size)
            assertEquals(0, alerts().size)
        }

    @Test
    fun `a titles step in a new process keeps the text of the push and what the pause action reported`() =
        runTest {
            allowNotifications()
            val first = notifier()
            first.post(content())
            first.showPauseStatus(content().target, PauseStatus.Paused)
            notifier().addTitles(content().target)
            val alert = alerts().single()
            assertEquals("Ransomware", alert.text(Notification.EXTRA_TITLE))
            assertEquals("Paused. Resume it from the Subscriptions tab.", alert.text(Notification.EXTRA_TEXT))
            assertEquals(3, alert.number)
            assertNull(alert.actions)
            assertTrue("First story" in alert.text(Notification.EXTRA_BIG_TEXT).orEmpty())
        }

    @Test
    fun `the lock screen version names no story`() =
        runTest {
            allowNotifications()
            notifier().postThenAddTitles(content())
            val public = alerts().single().publicVersion
            assertNull(public.lines())
            val shown = public.extras.keySet().mapNotNull { public.extras.getCharSequence(it)?.toString() }
            assertTrue(shown.none { it.contains("story") && it != "New threat alert" }, shown.toString())
            assertFalse(public.extras.containsKey("threatwatch.lines"))
        }

    @Test
    fun `one alert has no summary, two get one that opens the app`() {
        allowNotifications()
        val n = notifier()
        n.post(content(W1))
        assertTrue(shadowOf(notificationManager).allNotifications.none { it.flags and Notification.FLAG_GROUP_SUMMARY != 0 })
        n.post(content(W2))
        val summary = notificationManager.activeNotifications.single { it.tag == AlertNotifier.SUMMARY_TAG }.notification
        assertTrue(summary.flags and Notification.FLAG_GROUP_SUMMARY != 0)
        assertEquals(2, alerts().size)
        assertEquals(setOf(summary.group), alerts().map { it.group }.toSet())
        assertEquals(Notification.GROUP_ALERT_CHILDREN, summary.groupAlertBehavior)
        assertEquals(0, summary.flags and Notification.FLAG_AUTO_CANCEL, "cancelling a summary cancels its alerts")
        val open = shadowOf(summary.contentIntent)
        assertTrue(open.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertNull(open.savedIntent.data, "the summary opens the app, not one window")
        assertEquals(3, (alerts().map { shadowOf(it.contentIntent).requestCode } + open.requestCode).distinct().size)
    }

    @Test
    fun `a summary left over from earlier alerts goes when a new alert arrives alone`() {
        allowNotifications()
        val n = notifier()
        n.post(content(W1))
        n.post(content(W2))
        notificationManager.cancel(AlertNotifier.idFor(content(W1).target))
        notificationManager.cancel(AlertNotifier.idFor(content(W2).target))
        n.post(content(W1))
        assertEquals(listOf<String?>(null), notificationManager.activeNotifications.map { it.tag })
    }

    @Test
    @Config(sdk = [26])
    fun `the oldest supported version gets the titles, the group and the action`() =
        runTest {
            val n = notifier()
            n.postThenAddTitles(content(W1))
            n.postThenAddTitles(content(W2))
            assertEquals(2, alerts().size)
            assertEquals(1, notificationManager.activeNotifications.count { it.tag == AlertNotifier.SUMMARY_TAG })
            assertEquals(listOf("First story", "Second story", "Third story"), alerts().first().lines())
            assertEquals(BOTH_ACTIONS, alerts().first().actionTitles())
        }
}
