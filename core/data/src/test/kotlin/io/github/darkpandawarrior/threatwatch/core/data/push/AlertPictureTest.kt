package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.Notification
import android.graphics.Bitmap
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertPictureTest {
    private val drawn = mutableListOf<List<AlertStory>>()
    private val picture =
        AlertPicture {
            drawn += it
            Bitmap.createBitmap(PICTURE_PX, PICTURE_PX, Bitmap.Config.ARGB_8888)
        }
    private val story = AlertStory(Instant.parse("2026-10-23T13:32:00Z"), "Ransomware")

    private fun shown() = alerts().single()

    @Test
    fun `the picture comes with the titles, from the listed stories' times and sections`() =
        runTest {
            allowNotifications()
            val n = notifier(picture = picture)
            n.post(content())
            assertNull(shown().getLargeIcon(), "no picture before there is anything to draw")

            n.addTitles(content().target)

            assertNotNull(shown().getLargeIcon())
            assertEquals(listOf(story, story, story), drawn.single())
            assertEquals(listOf("First story", "Second story", "Third story"), shown().lines(), "the titles are still listed")
            val summary = shown().text(Notification.EXTRA_SUMMARY_TEXT).orEmpty()
            assertTrue(summary.startsWith("Dial shows Ransomware at "), summary)
        }

    @Test
    fun `the lock screen version has no picture`() =
        runTest {
            allowNotifications()
            notifier(picture = picture).postThenAddTitles(content())
            assertNull(shown().publicVersion.getLargeIcon())
            assertNull(shown().publicVersion.text(Notification.EXTRA_SUMMARY_TEXT))
        }

    @Test
    fun `a rewrite for an action keeps the picture, also in a new process`() =
        runTest {
            allowNotifications()
            notifier(picture = picture).postThenAddTitles(content())
            notifier(picture = picture).showPauseStatus(content().target, PauseStatus.Paused)
            assertNotNull(shown().getLargeIcon())
            assertEquals(drawn.first(), drawn.last())
            assertTrue(shown().text(Notification.EXTRA_SUMMARY_TEXT).orEmpty().startsWith("Dial shows "))
        }

    @Test
    fun `a picture that cannot be drawn leaves the titles`() =
        runTest {
            allowNotifications()
            notifier(picture = { error("no canvas") }).postThenAddTitles(content())
            assertNull(shown().getLargeIcon())
            assertNull(shown().text(Notification.EXTRA_SUMMARY_TEXT))
            assertEquals(listOf("First story", "Second story", "Third story"), shown().lines())
        }

    @Test
    fun `times the server sends in a form that does not read draw no picture`() =
        runTest {
            allowNotifications()
            val page = windowPage(listOf("One"))
            val api = WindowApi { page.copy(items = page.items.map { it.copy(publishedTs = "yesterday") }) }
            notifier(api, FlagStore(), picture).postThenAddTitles(content())
            assertNull(shown().getLargeIcon())
            assertEquals(listOf("One"), shown().lines())
        }
}
