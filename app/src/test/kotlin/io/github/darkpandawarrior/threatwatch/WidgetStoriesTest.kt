package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.database.BackendId
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.widget.WidgetStories
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WidgetStoriesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val fake = BackendId("https://fake.local/api/v1/")

    @Test
    fun `what was saved is read back by a new process, and nothing before the first save`() {
        assertNull(WidgetStories(context, fake).read())
        val story = StoryCard("k1", "Title", "", Instant.parse("2026-12-22T12:00:00Z"), "Ransomware", 0)
        WidgetStories(context, fake).save(listOf(story))
        assertEquals(listOf(story), WidgetStories(context, fake).read())
        WidgetStories(context, fake).save(emptyList())
        assertEquals(emptyList(), WidgetStories(context, fake).read())
    }

    @Test
    fun `headlines saved from one backend are not shown by a build for another`() {
        val story = StoryCard("k1", "Title", "", Instant.parse("2026-12-22T12:00:00Z"), "Ransomware", 0)
        WidgetStories(context, fake).save(listOf(story))
        assertNull(WidgetStories(context, BackendId("https://api.example.com/api/v1/")).read())
    }
}
