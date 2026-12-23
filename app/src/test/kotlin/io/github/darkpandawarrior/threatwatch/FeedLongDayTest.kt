package io.github.darkpandawarrior.threatwatch

import android.os.Looper
import kotlinx.coroutines.Dispatchers
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import io.github.darkpandawarrior.threatwatch.core.data.AllowListedErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.CrashSink
import io.github.darkpandawarrior.threatwatch.core.data.NewsRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedDestination
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals

/**
 * A day with far more stories than a page, read deep under its pinned heading while the saved feed is rewritten:
 * by each next page, and by new stories saved on top. The real Room list, so a reload is placed as in the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedLongDayTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    /** The stories span two hours, which is one day in UTC and two in some zones. */
    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    private fun card(
        key: String,
        title: String,
        time: String,
    ) = StoryCardDto(activityKey = key, title = title, atAGlance = "Glance", publishedTs = time, sectionLabel = "Ransomware", readTimeMinutes = 3)

    /** Newest first, and all on one day: "Story 1" is the newest of a hundred. */
    @Volatile
    private var stories =
        (1..100).map {
            val minute = 200 - it
            card("story-$it", "Story $it", "2026-12-20T%02d:%02d:00Z".format(8 + minute / 60, minute % 60))
        }

    /** Only what the feed asks: its pages, and no sections. */
    private val api =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ThreatWatchApi::class.java)) { _, method, args ->
            when (method.name) {
                "getFeed" -> {
                    val limit = args[0] as Int
                    val offset = args[1] as Int
                    val all = stories
                    val items = all.drop(offset).take(limit)
                    PageDto(
                        count = all.size, page = 1, size = limit, totalPages = 1, limit = limit, offset = offset,
                        hasNext = offset + items.size < all.size, hasPrevious = offset > 0, items = items,
                    )
                }
                "getSections" -> SectionsDto(emptyList())
                else -> error("not used by this test: ${method.name}")
            }
        } as ThreatWatchApi

    private val db =
        Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ThreatWatchDatabase::class.java).allowMainThreadQueries().build()

    private val reporter =
        AllowListedErrorReporter(
            object : CrashSink {
                override fun setCustomKey(
                    key: String,
                    value: String,
                ) = Unit

                override fun setUserId(id: String) = Unit

                override fun log(message: String) = Unit

                override fun recordException(throwable: Throwable) = Unit
            },
        )

    private val repository = NewsRepositoryImpl(api, reporter, db.feedDao(), db.storyDetailDao(), Clock.systemUTC(), SecretBox.Plain, Dispatchers.Unconfined)

    @After
    fun close() {
        db.close()
        TimeZone.setDefault(zone)
    }

    /** Lets Room's own threads answer and the screen take what they said. */
    private fun settle() {
        repeat(20) {
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
            rule.waitForIdle()
        }
    }

    private fun list(): SemanticsNodeInteraction = rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag("feed-story")))

    private fun story(number: Int) = rule.onNodeWithText("Story $number", useUnmergedTree = true)

    private fun viewModel() =
        FeedViewModel(repository, repository, SavedStateHandle(), FakeLiveCheck(), FakeInsightRepository(), Clock.systemUTC())

    @Test
    fun `with the day folded away its heading alone still loads the rest`() {
        val viewModel = viewModel()
        viewModel.onToggleDay(Instant.parse("2026-12-20T09:00:00Z").atZone(ZoneId.systemDefault()).toLocalDate())
        rule.setContent { TestTheme { FeedDestination(onOpenStory = {}, viewModel = viewModel) } }

        fun saved() = runBlocking { db.feedDao().count() }
        var rounds = 0
        while (saved() < 100 && rounds++ < 25) settle()

        assertEquals(100, saved())
    }

    @Test
    fun `the reader keeps their place deep in a long day as pages load and new stories are saved`() {
        val viewModel = viewModel()
        rule.setContent { TestTheme { FeedDestination(onOpenStory = {}, viewModel = viewModel) } }
        rule.waitUntil(TIMEOUT_MS) { rule.onAllNodes(hasTestTag("feed-story")).fetchSemanticsNodes().isNotEmpty() }

        // Row 0 is the day's heading, so row n is "Story n". Each step past a page loads the next and rewrites the list.
        for (target in 10..80 step 10) {
            rule.waitUntil(TIMEOUT_MS) { runCatching { list().performScrollToIndex(target) }.isSuccess }
            settle()
            story(target).assertIsDisplayed()
        }

        stories = (1..3).map { card("fresh-$it", "Fresh $it", "2026-12-20T12:0$it:00Z") } + stories
        runBlocking {
            repository.check()
            repository.show()
        }
        settle()

        story(80).assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
