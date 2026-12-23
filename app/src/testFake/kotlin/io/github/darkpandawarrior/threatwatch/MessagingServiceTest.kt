package io.github.darkpandawarrior.threatwatch

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.firebase.messaging.RemoteMessage
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertNotifier
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertTitles
import io.github.darkpandawarrior.threatwatch.push.AlertDialPicture
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeSeed
import io.github.darkpandawarrior.threatwatch.push.ThreatWatchMessagingService
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A data message through the real service and Hilt graph, as FCM delivers it to a process with no screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MessagingServiceTest {
    private val app = RuntimeEnvironment.getApplication() as ThreatWatchApp
    private val manager get() = app.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app, app.workManagerConfiguration)
    }

    @After
    fun signBackIn() = runBlocking { service().session.setSignedOut(false) }

    private fun service() = Robolectric.buildService(ThreatWatchMessagingService::class.java).create().get()

    private fun push(
        window: String,
        title: String = "Incident alert",
    ) = RemoteMessage.Builder("sender@fcm.googleapis.com")
        .setData(
            mapOf(
                "subscription_id" to FakeSeed.SUBSCRIPTION_ID,
                "window_id" to window,
                "title" to title,
                "body" to "Three new stories matched",
                "matched_count" to "3",
            ),
        ).build()

    private fun alerts() = manager.activeNotifications.filter { it.tag == null }.map { it.notification }

    private fun Notification.text(key: String) = extras.getCharSequence(key)?.toString()

    private fun Notification.opens() = shadowOf(contentIntent).savedIntent

    private fun link(window: String) = "threatwatch://alerts/${FakeSeed.SUBSCRIPTION_ID}/$window"

    @Test
    fun `a data message posts its title and body on the alerts channel and opens that window`() {
        service().onMessageReceived(push(FakeSeed.WINDOW_ID))

        val alert = alerts().single()
        assertEquals("Incident alert", alert.text(Notification.EXTRA_TITLE))
        assertEquals("Three new stories matched", alert.text(Notification.EXTRA_TEXT))
        assertEquals(ThreatWatchChannels.ALERTS, alert.channelId)
        assertNotNull(manager.getNotificationChannel(alert.channelId))
        assertTrue(shadowOf(alert.contentIntent).isActivity)
        assertEquals(MainActivity::class.java.name, alert.opens().component?.className)
        assertEquals(link(FakeSeed.WINDOW_ID), alert.opens().dataString)
    }

    @Test
    fun `the story titles are added to the alert afterwards`() = assertTitlesArrive()

    /** Expedited work would need a foreground service here, so the titles have to run as ordinary work. */
    @Test
    @Config(sdk = [30])
    fun `the story titles are added before Android 12 too`() = assertTitlesArrive()

    private fun assertTitlesArrive() {
        service().onMessageReceived(push(FakeSeed.WINDOW_ID))

        // The backend answers on its own threads, after its usual latency and a first token refresh.
        val deadline = System.nanoTime() + 15_000_000_000L
        fun lines() = alerts().single().extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        while (lines() == null && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        assertEquals(3, assertNotNull(lines(), "no titles in 15 s").size)
        assertEquals(link(FakeSeed.WINDOW_ID), alerts().single().opens().dataString)
    }

    @Test
    fun `five pushes in a burst are all posted while the backend does not answer`() {
        val windows = (1..5).map { "0d6b5c0e-9d57-4c8a-bd5a-00000000000$it" }
        val service = service()
        service.notifier = AlertNotifier(app, { AlertTitles(silentBackend()) { _, _ -> } }, service.session, AlertDialPicture(app))

        val start = System.nanoTime()
        windows.forEachIndexed { i, window -> service.onMessageReceived(push(window, "Alert $i")) }
        val millis = (System.nanoTime() - start) / 1_000_000

        // One wait for titles is 4 s, so a service that waited for any of them would be over this.
        assertTrue(millis < 3_000, "five pushes took $millis ms")
        assertEquals(
            windows.mapIndexed { i, window -> "Alert $i" to link(window) }.toSet(),
            alerts().map { it.text(Notification.EXTRA_TITLE) to it.opens().dataString }.toSet(),
        )
    }

    /** What FCM broadcasts for a notification message, which the SDK shows itself while the app is not on screen. */
    private fun notificationMessage(window: String) =
        Intent("com.google.android.c2dm.intent.RECEIVE")
            .putExtra("google.message_id", "id-$window")
            .putExtra("gcm.n.e", "1")
            .putExtra("gcm.n.title", "Incident alert")
            .putExtra("gcm.n.body", "Three new stories matched")
            .putExtra("subscription_id", FakeSeed.SUBSCRIPTION_ID)
            .putExtra("window_id", window)

    private fun signedOut(service: ThreatWatchMessagingService) = runBlocking { service.session.setSignedOut(true) }

    @Test
    fun `a data message is dropped once the user has signed out`() {
        val service = service()
        signedOut(service)

        service.onMessageReceived(push(FakeSeed.WINDOW_ID))

        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun `a notification message the SDK would show itself is dropped once the user has signed out`() {
        val service = service()
        signedOut(service)

        service.handleIntent(notificationMessage("0d6b5c0e-9d57-4c8a-bd5a-000000000011"))

        assertEquals(0, manager.activeNotifications.size)
    }

    /** The control for the test above: signed in, the same broadcast is shown. */
    @Test
    fun `a notification message is shown to a signed in user`() {
        service().handleIntent(notificationMessage("0d6b5c0e-9d57-4c8a-bd5a-000000000012"))

        assertEquals(1, manager.activeNotifications.size)
    }

    /** Every call suspends for good, as a request to a server that accepts and then says nothing does. */
    @Suppress("UNCHECKED_CAST")
    private fun silentBackend(): ThreatWatchApi {
        val never: suspend () -> Nothing = { awaitCancellation() }
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ThreatWatchApi::class.java)) { _, _, args ->
            (never as (Continuation<Any?>) -> Any?).invoke(args.last() as Continuation<Any?>)
        } as ThreatWatchApi
    }
}
