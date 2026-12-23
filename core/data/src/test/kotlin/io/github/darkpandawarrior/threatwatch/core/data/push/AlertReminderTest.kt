package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.KeyguardManager
import android.app.Notification
import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.data.subscription.PauseSender
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.data.subscription.model
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class AlertReminderTest {
    private val controls = FakeSubscriptionControls()

    @Before
    fun setUp() {
        allowNotifications()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    /** A notifier that keeps reminders in the real WorkManager, as the app's does. */
    private fun realNotifier(session: FlagStore = FlagStore()) =
        notifier(session = session).apply {
            queueReminder = { AlertReminderWorker.enqueue(context, it) }
            cancelReminders = { AlertReminderWorker.cancelAll(context) }
        }

    private fun TestScope.tapRemind(notifier: AlertNotifier = realNotifier()) {
        val intent = shadowOf(alerts().single().actions.last().actionIntent).savedIntent
        PauseFromAlert(context, controls, notifier, appScope()).start(intent) {}
        runCurrent()
    }

    private fun reminders(): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosByTag(AlertReminderWorker.TAG).get()

    /** The server, as the worker sees it: only [read] is used. */
    private class Server(
        var answer: Outcome<Subscription> = Outcome.Success(model(SUB, paused = false)),
    ) : PauseSender {
        var reads = 0

        override suspend fun send(
            id: String,
            paused: Boolean,
        ) = error("a reminder changes nothing")

        override suspend fun read(id: String) = answer.also { reads++ }
    }

    /**
     * Runs the work an hour later, in a new process: it has its input and nothing else from the tap. [attempt]
     * counts from 0, as WorkManager does.
     */
    private suspend fun fire(
        server: Server = Server(),
        session: FlagStore = FlagStore(),
        attempt: Int = 0,
    ): ListenableWorker.Result {
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ) = AlertReminderWorker(appContext, workerParameters, server, session, realNotifier(session))
            }
        return TestListenableWorkerBuilder<AlertReminderWorker>(context)
            .setInputData(AlertReminderWorker.inputFor(content()))
            .setRunAttemptCount(attempt)
            .setWorkerFactory(factory)
            .build()
            .doWork()
    }

    @Test
    fun `the second action is a private broadcast that needs an unlock, as Pause is`() {
        notifier().post(content())
        val (pause, remind) = alerts().single().actions.toList()
        assertEquals("Remind me in 1 hour", remind.title.toString())
        assertTrue(remind.isAuthenticationRequired)
        val sent = shadowOf(remind.actionIntent)
        assertTrue(sent.isBroadcast)
        assertTrue(sent.flags and android.app.PendingIntent.FLAG_IMMUTABLE != 0)
        assertEquals(AlertActionReceiver::class.java.name, sent.savedIntent.component?.className)
        assertEquals(shadowOf(pause.actionIntent).savedIntent.dataString, sent.savedIntent.dataString)
    }

    @Test
    fun `a tap takes the alert down and saves one reminder an hour out`() =
        runTest {
            val n = realNotifier()
            n.post(content())
            tapRemind(n)

            assertEquals(0, notificationManager.activeNotifications.size)
            val work = reminders().single()
            assertEquals(WorkInfo.State.ENQUEUED, work.state)
            assertEquals(TimeUnit.HOURS.toMillis(1), work.initialDelayMillis)
            assertEquals(emptyList(), controls.pauseCalls)
        }

    @Test
    fun `the group summary goes with the last alert, and stays while another shows`() =
        runTest {
            val n = realNotifier()
            n.post(content(W1))
            n.post(content(W2))
            n.remindLater(content(W1).target)
            assertEquals(2, notificationManager.activeNotifications.size, "one alert and the summary")
            n.remindLater(content(W2).target)
            assertEquals(0, notificationManager.activeNotifications.size)
        }

    @Test
    fun `an alert the user dismissed gets no reminder`() {
        val n = realNotifier()
        n.post(content())
        notificationManager.cancelAll()
        n.remindLater(content().target)
        assertEquals(emptyList(), reminders())
    }

    @Test
    fun `a reminder that cannot be saved leaves the alert`() {
        val n = notifier().apply { queueReminder = { error("no WorkManager") } }
        n.post(content())
        n.remindLater(content().target)
        assertEquals(1, alerts().size)
    }

    @Test
    fun `an hour later the same alert is posted again`() =
        runTest {
            assertEquals(ListenableWorker.Result.success(), fire())
            val alert = alerts().single()
            assertEquals("Ransomware", alert.text(Notification.EXTRA_TITLE))
            assertEquals("Three new stories matched", alert.text(Notification.EXTRA_TEXT))
            assertEquals(3, alert.number)
            assertEquals(BOTH_ACTIONS, alert.actionTitles())
        }

    @Test
    fun `nothing comes back for a paused or deleted subscription`() =
        runTest {
            for (answer in listOf(Outcome.Success(model(SUB, paused = true)), Outcome.Failure(DataError.NotFound))) {
                assertEquals(ListenableWorker.Result.success(), fire(Server(answer)))
                assertEquals(0, alerts().size)
            }
        }

    @Test
    fun `nothing comes back after sign-out, and the server is not asked`() =
        runTest {
            val server = Server()
            assertEquals(ListenableWorker.Result.success(), fire(server, FlagStore(signedOut = true)))
            assertEquals(0, server.reads)
            assertEquals(0, alerts().size)
        }

    @Test
    fun `nothing comes back once notifications are turned off`() =
        runTest {
            shadowOf(notificationManager).setNotificationsEnabled(false)
            assertEquals(ListenableWorker.Result.success(), fire())
            assertEquals(0, notificationManager.activeNotifications.size)
        }

    @Test
    fun `a server that cannot say is asked again, five times in all`() =
        runTest {
            val server = Server(Outcome.Failure(DataError.Network.Server(503)))
            assertEquals(ListenableWorker.Result.retry(), fire(server, attempt = 0))
            assertEquals(ListenableWorker.Result.retry(), fire(server, attempt = 3))
            assertEquals(ListenableWorker.Result.success(), fire(server, attempt = 4))
            assertEquals(0, alerts().size)
        }

    @Test
    fun `sign-out cancels the reminder and drops what it saved`() {
        val n = realNotifier()
        n.post(content())
        n.remindLater(content().target)
        n.clear()
        assertTrue(reminders().none { !it.state.isFinished })
    }

    @Test
    @Config(sdk = [30])
    fun `below API 31 a locked phone is told to unlock and the alert stays`() =
        runTest {
            val n = realNotifier()
            n.post(content())
            shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceLocked(true)
            tapRemind(n)
            assertEquals(emptyList(), reminders())
            assertEquals("Unlock your phone, then tap again.", alerts().single().text(Notification.EXTRA_TEXT))
            assertEquals(BOTH_ACTIONS, alerts().single().actionTitles())
        }
}
