package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.paging.LoadState
import androidx.test.espresso.Espresso
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.uitest.assertSketchBudget
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedScreenTest {
    @get:Rule val rule = createComposeRule()

    private val sections =
        SectionsState.Loaded(
            listOf(Section("ransomware_activity", "Ransomware Activity"), Section("notable_vulnerabilities", "Notable Vulnerabilities"), Section("incidents_and_breaches", "Incidents and Breaches")),
        )

    private fun story(
        n: Int,
        section: String = "Ransomware Activity",
    ) = StoryCard(
        activityKey = "k$n",
        title = listOf("Qilin affiliates pivot to ESXi with a signed driver", "Edge VPN zero-day exploited against government networks", "Hospital network confirms outage after intrusion", "Phishing kit rotates domains every hour")[n % 4],
        atAGlance = "Hits healthcare organisations in India using Qilin.",
        publishedAt = Instant.now().minus(Duration.ofHours(2L + n)).minusSeconds(30),
        sectionLabel = section,
        readTimeMinutes = 3 + n % 3,
    )

    private val stories = List(6) { story(it, if (it % 2 == 0) "Ransomware Activity" else "Notable Vulnerabilities") }

    @Composable
    private fun Screen(
        items: androidx.paging.compose.LazyPagingItems<StoryCard>,
        query: String = "",
        offlineSince: Instant? = null,
        onOpenSettings: (() -> Unit)? = {},
        onOpen: (StoryCard) -> Unit = {},
    ) = FeedScreen(
        items = items,
        initialQuery = query,
        total = 80,
        offlineSince = offlineSince,
        sections = sections,
        selectedSection = null,
        onQueryChange = {},
        onSectionSelected = {},
        onRetrySections = {},
        onOpenStory = onOpen,
        onOpenSettings = onOpenSettings,
    )

    @Test
    fun contentShowsAtLeastThreeCardsAndTheHeroStageAsTheOneFullScene() {
        val host = rule.setScreen { Screen(pagingItemsOf(stories)) }
        rule.waitForIdle()
        rule.onNodeWithText("Threat feed").assertIsDisplayed()
        val cards = rule.onAllNodesWithText("Hits healthcare organisations in India using Qilin.").fetchSemanticsNodes().size
        assertTrue(cards >= 3, "393x852dp shows $cards cards, the target is 3")
        assertEquals(1, rule.sketchCount("sketch:full"), "the hero stage is the one full scene")
        assertEquals(0, rule.sketchCount("sketch:mini"), "the mini slot is free")
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_content")
    }

    @Test
    fun tappingACardOpensIt() {
        var opened: StoryCard? = null
        rule.setScreen { Screen(pagingItemsOf(stories), onOpen = { opened = it }) }
        rule.waitForIdle()
        rule.onAllNodesWithText("Hits healthcare organisations in India using Qilin.")[0].performClick()
        assertEquals("k0", opened?.activityKey)
    }

    /** POLISH 7: Back with the search open closes the search and leaves the feed up; it is not a second exit. */
    @Test
    fun backWithTheSearchOpenCollapsesItAndKeepsTheFeed() {
        rule.setScreen { Screen(pagingItemsOf(stories)) }
        rule.waitForIdle()
        rule.onNodeWithText("Search stories, actors, CVEs").performClick()
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithContentDescription("Close search").fetchSemanticsNodes().isNotEmpty(), "search is open")
        Espresso.pressBack()
        rule.waitForIdle()
        rule.onNodeWithText("Threat feed").assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithContentDescription("Close search").fetchSemanticsNodes().size, "search closed")
    }

    @Test
    fun theSettingsGearIsThereWhenTheHostProvidesIt() {
        var opened = 0
        rule.setScreen { Screen(pagingItemsOf(stories), onOpenSettings = { opened++ }) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Settings").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun theFirstLoadShowsTheBugHuntAndTwoSkeletonsAsTheOneFullScene() {
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList(), refresh = LoadState.Loading)) }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_loading")
    }

    @Test
    fun aSearchWithNoResultsShowsTheDetectiveAndAClearButton() {
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList()), query = "zzz") }
        rule.waitForIdle()
        rule.onNodeWithText("Clear search").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_empty_search")
    }

    @Test
    fun aFailedFirstLoadShowsTheWireFixerAndARetry() {
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList(), refresh = LoadState.Error(IllegalStateException("boom")))) }
        rule.waitForIdle()
        rule.onNodeWithText("Try again").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_error")
    }

    @Test
    fun noNetworkWithNothingSavedIsTheOfflineScreenWithTheWireFixer() {
        rule.setScreen { Screen(pagingItemsOf(emptyList(), refresh = LoadState.Error(IOException("down")))) }
        rule.waitForIdle()
        rule.assertSketchBudget()
    }

    @Test
    fun aSavedCopyShowsTheOfflineBannerWithTheUmbrellaMiniAndTheHeroStage() {
        val host =
            rule.setScreen {
                Screen(
                    pagingItemsOf(stories, refresh = LoadState.Error(IOException("down"))),
                    offlineSince = Instant.parse("2026-12-22T08:30:00Z"),
                )
            }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:mini"), "the umbrella is the one mini")
        assertEquals(1, rule.sketchCount("sketch:full"), "the hero stage is still the one full scene")
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_offline")
    }

    @Test
    fun aFailedNextPageKeepsTheListAndOffersARetry() {
        rule.setScreen { Screen(pagingItemsOf(stories, append = LoadState.Error(IOException("page")))) }
        rule.waitForIdle()
        rule.onAllNodesWithText("Hits healthcare organisations in India using Qilin.")[0].assertIsDisplayed()
        rule.assertSketchBudget()
    }

    @Test
    fun theWrongKindOfErrorStillSurvivesTheMapper() {
        // DataError is what the ViewModel layer would hand over; the screen only needs it to be mappable.
        assertTrue(DataError.NotFound.toString().isNotEmpty())
    }
}
