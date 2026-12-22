package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import io.github.darkpandawarrior.threatwatch.core.data.subscription.PauseCoordinator
import io.github.darkpandawarrior.threatwatch.core.data.subscription.PauseSender
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionControlsImpl
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.data.subscription.model
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class AlertActionReceiverTest {
    private val controls = FakeSubscriptionControls()
    private var finished = 0

    @Before
    fun setUp() {
        allowNotifications()
    }

    /** A second notifier stands for the new process a tap can start: everything comes from the alert itself. */
    private fun TestScope.pauser(subscriptions: SubscriptionControls = controls) =
        PauseFromAlert(context, subscriptions, notifier(), appScope())

    private fun TestScope.tap(
        pauser: PauseFromAlert,
        intent: Intent = pauseIntent(),
    ) {
        pauser.start(intent) { finished++ }
        runCurrent()
    }

    private fun pauseIntent(): Intent = shadowOf(alerts().single().actions.single().actionIntent).savedIntent

    private fun serverSays(paused: Boolean) =
        controls.setState(SUB, PauseUiState(desired = paused, confirmed = paused, syncing = false))

    private fun Notification.actionTitles() = actions.orEmpty().map { it.title.toString() }

    private fun shownText() = alerts().single().text(Notification.EXTRA_TEXT)

    @Test
    fun `the action is an immutable explicit broadcast to a private receiver and needs an unlock`() {
        notifier().post(content())
        val action = alerts().single().actions.single()
        assertEquals("Pause subscription", action.title.toString())
        assertTrue(action.isAuthenticationRequired)
        val pending = shadowOf(action.actionIntent)
        assertTrue(pending.isBroadcast)
        assertTrue(pending.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertEquals(AlertActionReceiver::class.java.name, pending.savedIntent.component?.className)
        assertEquals("threatwatch://alerts/$SUB/$W1", pending.savedIntent.dataString)
        val receiver = context.packageManager.getReceiverInfo(ComponentName(context, AlertActionReceiver::class.java), 0)
        assertFalse(receiver.exported)
    }

    @Test
    fun `a tap pauses once, says so and drops the action`() =
        runTest {
            notifier().postThenAddTitles(content())
            tap(pauser())
            assertEquals(listOf(SUB to true), controls.pauseCalls)
            assertEquals("Pausing this subscription.", shownText())
            assertEquals(emptyList(), alerts().single().actionTitles())
            assertEquals(0, finished, "the broadcast stays open until the server answers")

            serverSays(true)
            runCurrent()
            val alert = alerts().single()
            assertEquals("Paused. Resume it from the Subscriptions tab.", shownText())
            assertEquals(emptyList(), alert.actionTitles())
            val expanded = alert.text(Notification.EXTRA_BIG_TEXT)
            assertEquals("Paused. Resume it from the Subscriptions tab.\nFirst story\nSecond story\nThird story", expanded)
            assertEquals("Ransomware", alert.text(Notification.EXTRA_TITLE))
            assertEquals("threatwatch://alerts/$SUB/$W1", shadowOf(alert.contentIntent).savedIntent.dataString)
            assertEquals(1, finished)
        }

    @Test
    fun `a rejected pause says so and keeps the action`() =
        runTest {
            notifier().post(content())
            tap(pauser())
            serverSays(false)
            runCurrent()
            assertEquals("Could not pause. Try again.", shownText())
            assertEquals(listOf("Pause subscription"), alerts().single().actionTitles())
            assertEquals(1, finished)
        }

    @Test
    fun `no answer in eight seconds says it could not confirm and finishes`() =
        runTest {
            notifier().post(content())
            tap(pauser())
            testScheduler.advanceTimeBy(7_999)
            runCurrent()
            assertEquals(0, finished)
            advanceUntilIdle()
            assertEquals("Could not confirm. Open the app to check.", shownText())
            assertEquals(listOf("Pause subscription"), alerts().single().actionTitles())
            assertEquals(1, finished)
        }

    @Test
    fun `a pause the server applied but never answered still says paused`() =
        runTest {
            val server =
                object : PauseSender {
                    override suspend fun send(
                        id: String,
                        paused: Boolean,
                    ) = Outcome.Failure(DataError.Network.Timeout)

                    override suspend fun read(id: String) = Outcome.Success(model(id, paused = true))
                }
            val coordinator = PauseCoordinator(server, SubscriptionCache(), appScope())
            notifier().post(content())
            tap(pauser(SubscriptionControlsImpl(coordinator, FakeSubscriptionRepository(), appScope())))
            advanceUntilIdle()
            assertEquals("Paused. Resume it from the Subscriptions tab.", shownText())
            assertEquals(1, finished)
        }

    /** A server that records each PATCH and answers [reply] after a moment; a read back gives [readBack]. */
    private class ScriptedServer(
        private val reply: Outcome<Subscription>,
        private val readBack: Outcome<Subscription> = Outcome.Success(model(SUB, paused = false)),
    ) : PauseSender {
        val patches = mutableListOf<Boolean>()

        override suspend fun send(
            id: String,
            paused: Boolean,
        ): Outcome<Subscription> {
            patches += paused
            delay(100)
            return reply
        }

        override suspend fun read(id: String) = readBack
    }

    /** The real coordinator behind the alert, holding [held] as its copy of the subscription. */
    private fun TestScope.pauserFor(
        server: PauseSender,
        held: Subscription? = null,
    ): PauseFromAlert {
        val cache = SubscriptionCache()
        held?.let(cache::put)
        val coordinator = PauseCoordinator(server, cache, appScope())
        return pauser(SubscriptionControlsImpl(coordinator, FakeSubscriptionRepository(), appScope()))
    }

    @Test
    fun `a copy here that already says paused does not stand in for asking the server`() =
        runTest {
            val server = ScriptedServer(Outcome.Success(model(SUB, paused = true)))
            notifier().post(content())
            tap(pauserFor(server, held = model(SUB, paused = true)))
            assertEquals("Pausing this subscription.", shownText())
            advanceUntilIdle()
            assertEquals(listOf(true), server.patches)
            assertEquals("Paused. Resume it from the Subscriptions tab.", shownText())
            assertEquals(1, finished)
        }

    @Test
    fun `a rejection is not hidden by a copy here that already says paused`() =
        runTest {
            val server = ScriptedServer(Outcome.Failure(DataError.NotFound))
            notifier().post(content())
            tap(pauserFor(server, held = model(SUB, paused = true)))
            advanceUntilIdle()
            assertEquals(listOf(true), server.patches)
            assertEquals("Could not pause. Try again.", shownText())
        }

    @Test
    fun `a lost reply and a failed read back say it could not be confirmed`() =
        runTest {
            val server =
                ScriptedServer(
                    reply = Outcome.Failure(DataError.Network.Timeout),
                    readBack = Outcome.Failure(DataError.Network.NoConnection),
                )
            notifier().post(content())
            tap(pauserFor(server))
            advanceUntilIdle()
            assertEquals("Could not confirm. Open the app to check.", shownText())
            assertEquals(listOf("Pause subscription"), alerts().single().actionTitles())
            assertEquals(1, finished)
        }

    @Test
    fun `a lost reply that the read back shows was not applied says it failed`() =
        runTest {
            notifier().post(content())
            tap(pauserFor(ScriptedServer(Outcome.Failure(DataError.Network.Server(503)))))
            advanceUntilIdle()
            assertEquals("Could not pause. Try again.", shownText())
        }

    @Test
    fun `a bad link or another action does nothing but finish`() =
        runTest {
            notifier().post(content())
            val good = pauseIntent()
            val pauser = pauser()
            val bad =
                listOf(
                    Intent(good).setData(null),
                    Intent(good).setData(android.net.Uri.parse("threatwatch://alerts/../../x")),
                    Intent(good).setAction("something.else"),
                )
            bad.forEach { tap(pauser, it) }
            assertEquals(emptyList(), controls.pauseCalls)
            assertEquals("Three new stories matched", shownText())
            assertEquals(bad.size, finished)
        }

    @Test
    fun `titles that arrive after the tap keep the paused state`() =
        runTest {
            val api = WindowApi()
            val notifier = notifier(api)
            val pauser = PauseFromAlert(context, controls, notifier, appScope())
            api.answer = {
                tap(pauser)
                serverSays(true)
                runCurrent()
                windowPage(listOf("Late story"))
            }
            notifier.postThenAddTitles(content())
            assertEquals("Paused. Resume it from the Subscriptions tab.", shownText())
            assertEquals("Paused. Resume it from the Subscriptions tab.\nLate story", alerts().single().text(Notification.EXTRA_BIG_TEXT))
            assertEquals(emptyList(), alerts().single().actionTitles())
        }

    @Test
    fun `a result does not bring back an alert the user dismissed`() =
        runTest {
            notifier().post(content())
            tap(pauser())
            notificationManager.cancelAll()
            serverSays(true)
            runCurrent()
            assertEquals(0, alerts().size)
            assertEquals(1, finished)
        }

    @Test
    @Config(sdk = [30])
    fun `below API 31 a locked phone is told to unlock and nothing is sent`() =
        runTest {
            notifier().post(content())
            shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceLocked(true)
            tap(pauser())
            assertEquals(emptyList(), controls.pauseCalls)
            assertEquals("Unlock your phone, then pause again.", shownText())
            assertEquals(listOf("Pause subscription"), alerts().single().actionTitles())
            assertEquals(1, finished)
        }

    @Test
    @Config(sdk = [30])
    fun `below API 31 an unlocked phone pauses`() =
        runTest {
            notifier().post(content())
            tap(pauser())
            serverSays(true)
            runCurrent()
            assertEquals(listOf(SUB to true), controls.pauseCalls)
            assertEquals("Paused. Resume it from the Subscriptions tab.", shownText())
            assertNull(alerts().single().actions)
        }
}
