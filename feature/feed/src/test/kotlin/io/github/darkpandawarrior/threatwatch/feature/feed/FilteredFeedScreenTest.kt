package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.test.espresso.Espresso
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.insight.LeftOut
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FeedFiltersCodec
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals

/** The filtered list behind [FilteredFeedRoute], driven by the real view model. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FilteredFeedScreenTest {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val published = Instant.parse("2026-12-20T09:00:00Z")

    // The cards say how long ago, so the pictures are taken at one moment.
    private val atOneMoment = { published.plusSeconds(47 * 3_600 + 1_800) }

    private val repo =
        FakeNewsRepository().apply {
            sectionsResults = ArrayDeque(listOf(Outcome.Success(listOf(Section("ransomware_activity", "Ransomware Activity")))))
            feedStories = {
                listOf(
                    story("a", "Qilin affiliates pivot to ESXi with a signed driver", published),
                    story("b", "Hospital network confirms outage after intrusion", published.minusSeconds(3_600)),
                )
            }
        }

    private fun story(
        key: String,
        title: String,
        at: Instant,
    ) = card(key).copy(title = title, atAGlance = "Hits healthcare organisations in India using Qilin.", sectionLabel = "Ransomware Activity", publishedAt = at)

    /** The shared fake, but with the load states a real pager reports. */
    private val news =
        object : NewsRepository by repo {
            override fun feed(
                query: FeedQuery,
                onTotal: ((Int) -> Unit)?,
            ): Flow<PagingData<StoryCard>> =
                flow {
                    repo.feedCalls += query
                    val stories = repo.feedStories(query)
                    onTotal?.invoke(stories.size)
                    val done = LoadState.NotLoading(endOfPaginationReached = true)
                    emit(PagingData.from(stories, LoadStates(done, done, done)))
                }
        }

    private var backs = 0
    private var unreadable = 0
    private var watched: Watch? = null

    private fun filters(
        field: FilterField,
        vararg values: String,
    ) = FeedFilters(entities = SubscriptionFilters().with(field, values.toList()))

    // The bar says when the list was loaded, so the clock is fixed too, or the pictures would change with the hour.
    private fun viewModel(encoded: String) =
        FeedViewModel(
            news,
            FakeFeedCacheStatus(),
            SavedStateHandle(mapOf("encodedFilters" to encoded)),
            FakeLiveCheck(),
            FakeInsightRepository(),
            Clock.fixed(atOneMoment(), ZoneOffset.UTC),
        )

    private fun open(filters: FeedFilters) = openEncoded(FeedFiltersCodec.encode(filters))

    private fun openEncoded(encoded: String): FeedViewModel {
        val viewModel = viewModel(encoded)
        rule.setScreen {
            FilteredFeedDestination(
                onBack = { backs++ },
                onOpenStory = {},
                onWatch = { watched = it },
                onUnreadableFilters = { unreadable++ },
                viewModel = viewModel,
                now = atOneMoment,
            )
        }
        rule.waitForIdle()
        return viewModel
    }

    private fun count(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    @Test
    fun theTappedNameIsTheTitleAndNothingOfTheMastheadIsThere() {
        open(filters(FilterField.Actors, "Qilin"))

        rule.onNode(hasText("Qilin") and isHeading()).assertIsDisplayed()
        rule.onNodeWithText("2 stories").assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove filter Actors: Qilin").assertIsDisplayed()
        rule.onNodeWithContentDescription("Filters, 1 active").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, backs)
        assertEquals(0, count("Threat feed"))
        assertEquals(0, count("Search stories, actors, CVEs"))
        assertEquals(0, count("All"))
    }

    @Test
    fun watchHandsOverTheValueOnScreen() {
        open(filters(FilterField.Actors, "Qilin"))

        rule.onNodeWithContentDescription("Watch").performClick()

        assertEquals("Qilin", watched?.seed?.name)
        assertEquals(mapOf("actors" to listOf("Qilin")), watched?.seed?.filters)
    }

    @Test
    fun aCveCannotBeWatchedAndTheScreenSaysSo() {
        open(FeedFilters(cves = listOf("CVE-2026-12345")))

        rule.onNode(hasText("CVE-2026-12345") and isHeading()).assertIsDisplayed()
        rule.onNodeWithText("CVEs cannot be watched. Subscriptions have no CVE filter.").assertIsDisplayed()
        assertEquals(0, rule.onAllNodes(hasContentDescription("Watch")).fetchSemanticsNodes().size)
    }

    @Test
    fun aCveBesideASupportedNameIsLeftOutOfTheWatch() {
        open(filters(FilterField.Actors, "Qilin").copy(cves = listOf("CVE-2026-12345")))

        rule.onNodeWithText("Filtered stories").assertIsDisplayed()
        assertEquals(0, count("CVEs cannot be watched. Subscriptions have no CVE filter."))
        rule.onNodeWithContentDescription("Watch").performClick()
        assertEquals(listOf(LeftOut.Cve), watched?.leftOut)

        rule.onNodeWithContentDescription("Remove filter CVE-2026-12345").performClick()
        rule.waitForIdle()
        rule.onNode(hasText("Qilin") and isHeading()).assertIsDisplayed()
    }

    @Test
    fun aCategoryIsCalledByItsSectionName() {
        open(filters(FilterField.Categories, "ransomware_activity"))

        rule.onNode(hasText("Ransomware Activity") and isHeading()).assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove filter Categories: Ransomware Activity").assertIsDisplayed()
    }

    @Test
    fun removingTheLastFilterGoesBackOnce() {
        open(filters(FilterField.Actors, "Qilin"))

        rule.onNodeWithContentDescription("Remove filter Actors: Qilin").performClick()
        rule.waitForIdle()

        assertEquals(1, backs)
        assertEquals(1, repo.feedCalls.size, "the whole feed was not asked for on the way out")
    }

    @Test
    fun anEmptiedSheetGoesBackOnlyOnceItIsClosed() {
        open(FeedFilters(ransomware = true))
        rule.onNodeWithContentDescription("Filters, 1 active").performClick()
        rule.waitForIdle()

        rule.onNode(hasText("Ransomware only") and androidx.compose.ui.test.isToggleable()).performClick()
        rule.waitForIdle()
        assertEquals(0, backs, "still choosing")

        Espresso.pressBack()
        rule.waitForIdle()
        assertEquals(1, backs)
    }

    @Test
    fun filtersThatCannotBeReadAreReportedAndTheScreenLeaves() {
        openEncoded("not filters")

        assertEquals(1, unreadable)
        assertEquals(1, backs)
        assertEquals(0, repo.feedCalls.size)
    }

    @Test
    fun theFilteredList() {
        val viewModel = viewModel(FeedFiltersCodec.encode(filters(FilterField.Categories, "ransomware_activity")))
        val host = rule.setScreen { FilteredFeedDestination(onBack = {}, onOpenStory = {}, onWatch = {}, viewModel = viewModel, now = atOneMoment) }
        rule.waitForIdle()
        rule.onNode(hasContentDescription("Back")).assertIsDisplayed()
        rule.captureVariants(host, "feed_pivot")
    }

    @Test
    fun theFilteredListOfACve() {
        val viewModel = viewModel(FeedFiltersCodec.encode(FeedFilters(cves = listOf("CVE-2026-12345"))))
        val host = rule.setScreen { FilteredFeedDestination(onBack = {}, onOpenStory = {}, onWatch = {}, viewModel = viewModel, now = atOneMoment) }
        rule.waitForIdle()
        rule.captureVariants(host, "feed_pivot_cve")
    }

    @Test
    fun `opened from the subscription editor it offers no Watch`() {
        val viewModel = viewModel(FeedFiltersCodec.encode(filters(FilterField.Actors, "Akira")))
        rule.setScreen {
            FilteredFeedDestination(onBack = {}, onOpenStory = {}, onWatch = {}, viewModel = viewModel, now = atOneMoment, showWatch = false)
        }
        rule.waitForIdle()
        rule.onNodeWithText("Akira").assertExists()
        assertEquals(0, rule.onAllNodes(hasContentDescription("Watch")).fetchSemanticsNodes().size)
    }
}
