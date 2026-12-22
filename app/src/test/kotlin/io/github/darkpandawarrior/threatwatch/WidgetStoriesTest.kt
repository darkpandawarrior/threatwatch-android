package io.github.darkpandawarrior.threatwatch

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

    @Test
    fun `what was saved is read back by a new process, and nothing before the first save`() {
        assertNull(WidgetStories(context).read())
        val story = StoryCard("k1", "Title", "", Instant.parse("2026-12-22T12:00:00Z"), "Ransomware", 0)
        WidgetStories(context).save(listOf(story))
        assertEquals(listOf(story), WidgetStories(context).read())
        WidgetStories(context).save(emptyList())
        assertEquals(emptyList(), WidgetStories(context).read())
    }
}
