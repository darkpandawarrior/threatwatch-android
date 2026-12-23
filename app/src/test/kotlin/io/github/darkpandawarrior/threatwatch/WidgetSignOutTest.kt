package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.database.BackendId
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.widget.WidgetStories
import io.github.darkpandawarrior.threatwatch.widget.fetchWidgetStories
import io.github.darkpandawarrior.threatwatch.widget.followSessionInWidget
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The widget is read without opening the app, so it keeps nothing once the reader has signed out. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WidgetSignOutTest {
    private val stories = WidgetStories(RuntimeEnvironment.getApplication(), BackendId("test"))
    private val story = StoryCard("k1", "Title", "", Instant.parse("2026-12-22T12:00:00Z"), "Ransomware", 0)
    private val signedOut = MutableStateFlow(false)
    private val news = FakeNewsRepository().apply { widgetStories = listOf(story) }

    @Before
    fun empty() = stories.clear()

    @Test
    fun `signing out empties the widget's copy and redraws it`() = runTest {
        stories.save(listOf(story))
        var redrawn = 0
        backgroundScope.launch { followSessionInWidget(signedOut, stories, redraw = { redrawn++ }, refresh = {}) }
        runCurrent()
        assertEquals(listOf(story), stories.read())
        assertEquals(0, redrawn)

        signedOut.value = true
        runCurrent()

        assertNull(stories.read())
        assertEquals(1, redrawn)
    }

    @Test
    fun `signing in again redraws the widget and asks for headlines`() = runTest {
        var redrawn = 0
        var refreshed = 0
        backgroundScope.launch { followSessionInWidget(signedOut, stories, redraw = { redrawn++ }, refresh = { refreshed++ }) }
        runCurrent()
        assertEquals(0, refreshed, "a process that starts signed in has nothing to catch up on")

        signedOut.value = true
        runCurrent()
        signedOut.value = false
        runCurrent()

        assertEquals(2, redrawn)
        assertEquals(1, refreshed)
    }

    @Test
    fun `a refresh for a signed-out reader keeps nothing`() = runTest {
        signedOut.value = true
        stories.save(listOf(story))

        fetchWidgetStories(news, stories, signedOut)

        assertNull(stories.read())
    }

    @Test
    fun `a sign-out while the server is answering keeps nothing either`() = runTest {
        news.onWidgetHead = { signedOut.value = true }

        fetchWidgetStories(news, stories, signedOut)

        assertNull(stories.read())
    }

    @Test
    fun `a sign-out that clears between the check and the save keeps nothing`() = runTest {
        var reads = 0
        // The second read is the one after the fetch: it answers "signed in", and the sign-out lands before the save.
        val lateSignOut = flow {
            val answer = signedOut.value
            if (++reads == 2) {
                signedOut.value = true
                stories.clear()
            }
            emit(answer)
        }

        fetchWidgetStories(news, stories, lateSignOut)

        assertNull(stories.read())
    }

    @Test
    fun `a signed-in refresh saves what came and says when nothing did`() = runTest {
        assertEquals(true, fetchWidgetStories(news, stories, signedOut))
        assertEquals(listOf(story), stories.read())

        news.widgetStories = null
        assertEquals(false, fetchWidgetStories(news, stories, signedOut))
        assertEquals(listOf(story), stories.read())
    }
}
