package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.Notification
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.util.UUID
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * 200 pushes drawn from one seed: 90 alert windows of ten subscriptions, many of them delivered again, two
 * subscriptions paused and two deleted since, titles arriving late or not at all, and alerts swiped away in
 * between. After every step there is at most one alert a window, only its own stories under it, never more
 * than the cap, and the newest push is showing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushScaleTest {
    private class Window(
        val number: Int,
        val target: AlertTarget,
    )

    private fun uuid(random: Random) = UUID(random.nextLong(), random.nextLong()).toString()

    private fun showing(): Map<Int, Notification> =
        notificationManager.activeNotifications.filter { it.tag == null }.also { live ->
            assertEquals(live.size, live.map { it.id }.toSet().size, "two notifications share an id")
        }.associate { it.id to it.notification }

    @Test
    fun `200 pushes with repeats keep one alert a window under Android's limit`() =
        runTest {
            val seed = scaleSeed("push", 4004)
            val random = Random(seed)
            allowNotifications()
            val subscriptions = List(10) { uuid(random) }
            val deleted = subscriptions.takeLast(2).toSet()
            val windows = List(WINDOWS) { Window(it, AlertTarget(subscriptions[random.nextInt(10)], uuid(random))) }
            val byId = windows.associateBy { AlertNotifier.idFor(it.target) }
            assertEquals(WINDOWS, byId.size, "seed $seed: two windows got one notification id")

            fun page(window: Window): WindowMatchesDto = windowPage(List(3) { "Window ${window.number} story $it" })
            val api = WindowApi()
            val notifier = notifier(api)
            var pushes = 0
            var repeats = 0
            var forDeleted = 0
            var titled = 0
            var swiped = 0
            var most = 0
            val pushed = mutableSetOf<Int>()
            val waitingForTitles = mutableListOf<Window>()

            fun check(step: String) {
                val live = showing()
                most = maxOf(most, live.size)
                assertTrue(live.size <= MAX_ALERTS, "seed $seed, $step: ${live.size} alerts showing")
                assertTrue(
                    notificationManager.activeNotifications.size <= ANDROID_LIMIT,
                    "seed $seed, $step: more notifications than Android keeps",
                )
                live.forEach { (id, notification) ->
                    val window = byId.getValue(id)
                    notification.lines()?.forEach { line ->
                        assertTrue(line.startsWith("Window ${window.number} story "), "seed $seed, $step: window ${window.number} lists $line")
                    }
                }
                val summaries = notificationManager.activeNotifications.count { it.tag != null }
                if (live.size >= 2) assertEquals(1, summaries, "seed $seed, $step: summaries")
            }

            val took =
                measureTime {
                    while (pushes < PUSHES) {
                        when (random.nextInt(10)) {
                            in 0..5 -> {
                                val window = windows[random.nextInt(WINDOWS)]
                                if (!pushed.add(window.number)) repeats++
                                if (window.target.subscriptionId in deleted) forDeleted++
                                pushes++
                                // The order of arrival is the notification's time, so two pushes may not share a millisecond.
                                Thread.sleep(2)
                                assertTrue(notifier.post(PushContent(window.target, "Watch", "Window ${window.number}", 3)))
                                waitingForTitles += window
                                assertTrue(AlertNotifier.idFor(window.target) in showing(), "seed $seed, push $pushes: the newest is not showing")
                                check("push $pushes")
                            }
                            in 6..8 -> {
                                if (waitingForTitles.isEmpty()) continue
                                val window = waitingForTitles.removeAt(random.nextInt(waitingForTitles.size))
                                val offline = random.nextInt(8) == 0
                                api.answer = {
                                    when {
                                        offline -> throw IOException("offline")
                                        window.target.subscriptionId in deleted ->
                                            throw HttpException(Response.error<Unit>(404, """{"detail":"gone"}""".toResponseBody()))
                                        else -> page(window)
                                    }
                                }
                                val before = showing().keys
                                notifier.addTitles(window.target)
                                assertEquals(before, showing().keys, "seed $seed: titles brought an alert back or took one down")
                                titled++
                                check("titles of window ${window.number}")
                            }
                            else -> {
                                val id = showing().keys.randomOrNull(random) ?: continue
                                notificationManager.cancel(id)
                                swiped++
                            }
                        }
                    }
                }
            showing().forEach { (id, notification) ->
                if (byId.getValue(id).target.subscriptionId in deleted) {
                    assertEquals(null, notification.lines(), "seed $seed: a deleted subscription has no titles")
                }
            }
            scaleResult(
                "push",
                "pushes=$pushes windows=${pushed.size} repeats=$repeats forDeletedSubscriptions=$forDeleted titleRuns=$titled " +
                    "swiped=$swiped mostShowing=$most cap=$MAX_ALERTS androidLimit=$ANDROID_LIMIT wall=$took",
            )
        }

    private companion object {
        const val PUSHES = 200
        const val WINDOWS = 90

        /** The most alerts the app keeps showing. */
        const val MAX_ALERTS = AlertNotifier.MAX_ALERTS

        /** NotificationManagerService.MAX_PACKAGE_NOTIFICATIONS: past it a new notification is dropped. */
        const val ANDROID_LIMIT = 50
    }
}
