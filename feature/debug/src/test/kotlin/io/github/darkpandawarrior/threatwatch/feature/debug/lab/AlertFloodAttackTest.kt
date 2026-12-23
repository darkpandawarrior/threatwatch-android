package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertNotifier
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertTitles
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertFloodAttackTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** The alerts showing, without the group summary. */
    private fun alerts() = notifications.activeNotifications.filter { it.tag == null }

    @Before
    fun aPhoneWithNotificationsOn() {
        shadowOf(context).grantPermissions("android.permission.POST_NOTIFICATIONS")
        val launcher = ComponentName(context, "Launcher")
        val manager = shadowOf(context.packageManager)
        manager.addActivityIfNotPresent(launcher)
        manager.addIntentFilterForActivity(launcher, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    private fun notifier(): AlertNotifier {
        val signedIn =
            object : SessionFlagStore {
                override val signedOut = MutableStateFlow(false)

                override suspend fun setSignedOut(value: Boolean) = Unit
            }
        return AlertNotifier(context, { error("no titles in this test") as AlertTitles }, signedIn, { error("no picture in this test") })
    }

    /** As [notifier], without the work it queues for story titles, which this test has no WorkManager for. */
    private fun poster(real: AlertNotifier) =
        object : AlertPoster by real {
            override fun deliver(content: PushContent) = real.post(content)
        }

    private fun push(n: Int) =
        PushContent(AlertTarget("8127922c-a1f5-47c1-ac3e-9886058a9dce", "0d6b5c0e-9d57-4c8a-bd5a-${n.toString().padStart(12, '0')}"), "Real $n", null, 1)

    @Test
    fun `the app's notifier shows at most its cap, and the lab's alerts are taken down`() {
        val real = notifier()

        val run = runBlocking { AlertFloodAttack(poster(real), SettingsBackend()).play() }

        assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
        assertEquals(listOf("60", "${AlertNotifier.MAX_ALERTS}", "yes"), run.facts)
        assertEquals(emptyList<AlertTarget>(), real.showing())
    }

    @Test
    fun `with an alert of yours showing the flood does not run, and it stays`() {
        val real = notifier()
        real.post(push(1))

        val run = runBlocking { AlertFloodAttack(poster(real), SettingsBackend()).play() }

        assertEquals(AttackOutcome.NotTested, run.verdict.outcome, run.verdict.toString())
        assertEquals(listOf(push(1).target), real.showing())
    }

    @Test
    fun `a flood that never reaches the cap is not tested`() {
        val real = notifier()
        var sent = 0
        val few =
            object : AlertPoster by real {
                override fun deliver(content: PushContent) = sent++ < AlertNotifier.MAX_ALERTS && real.post(content)
            }

        val run = runBlocking { AlertFloodAttack(few, SettingsBackend()).play() }

        assertEquals(AttackOutcome.NotTested, run.verdict.outcome, run.verdict.toString())
    }

    @Test
    fun `a poster with no cap is reported as got through`() {
        val shown = mutableListOf<AlertTarget>()
        val uncapped =
            object : AlertPoster {
                override fun post(content: PushContent) = shown.add(content.target)

                override fun showing() = shown.toList()

                override fun remove(targets: Collection<AlertTarget>) {
                    shown.removeAll(targets.toSet())
                }
            }

        val run = runBlocking { AlertFloodAttack(uncapped, SettingsBackend()).play() }

        assertEquals(AttackOutcome.GotThrough, run.verdict.outcome)
        assertEquals("60", run.facts[1])
        assertEquals(emptyList<AlertTarget>(), shown, "the lab's alerts are taken down")
    }

    @Test
    fun `alerts left by a process that died are taken down on the next start`() {
        val real = notifier()
        real.post(push(1))
        real.post(PushContent(AlertTarget(push(1).target.subscriptionId, "${LAB_WINDOWS}000000000001"), "Attack lab", null, 1))

        // A new process: nothing in memory, only what the system still shows.
        val next = notifier()
        LabCleanup(next).run()

        assertEquals(listOf(push(1).target), next.showing())
    }

    @Test
    fun `with notifications off the flood is not tested`() {
        shadowOf(context).denyPermissions("android.permission.POST_NOTIFICATIONS")

        val run = runBlocking { AlertFloodAttack(poster(notifier()), SettingsBackend()).play() }

        assertEquals(AttackOutcome.NotTested, run.verdict.outcome)
    }
}
