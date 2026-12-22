package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertTrue

/** What the list does while the reader changes what it is asked for: no row may travel across another. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedQueryChangeTest {
    @get:Rule val rule = createComposeRule()

    private val now = Instant.parse("2026-12-22T12:00:00Z")
    private val day = now.atZone(ZoneOffset.UTC).toLocalDate()

    private fun card(n: Int) =
        StoryCard("k$n", "Story number $n about an intrusion", "The glance of story $n.", now.minusSeconds(3_600L * n), "Ransomware Activity", 3)

    private fun rows(
        query: FeedQuery,
        vararg numbers: Int,
    ): List<FeedRow> = listOf(FeedRow.Day(day, query = query)) + numbers.map { FeedRow.Story(card(it), day) }

    @Composable
    private fun Screen(
        items: LazyPagingItems<FeedRow>,
        typed: String = "",
    ) = FeedScreen(
        items = items,
        initialQuery = typed,
        total = 3,
        offlineSince = null,
        sections = SectionsState.Loading,
        selectedSection = null,
        onQueryChange = {},
        onSectionSelected = {},
        onRetrySections = {},
        onOpenStory = {},
        now = { now },
    )

    /** Screens are shown still in tests. This one moves, in a window that has the focus. */
    private val focused =
        object : WindowInfo {
            override val isWindowFocused = true
        }

    @Composable
    private fun Moving(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalReducedMotion provides false, LocalWindowInfo provides focused, content = content)

    @Test
    fun `typing changes nothing in the list until its own results arrive`() {
        // "h" is in the box, and the rows are still those of the plain feed, which leads with its newest story.
        rule.setScreen { Screen(pagingItemsOf(rows(FeedQuery(), 1, 2)), typed = "h") }
        rule.waitForIdle()

        rule.onNodeWithText("The glance of story 1.").assertExists()
    }

    @Test
    fun `the results of another query are placed, not flown in from where the old list had them`() {
        val loaded = LoadStates(LoadState.NotLoading(false), LoadState.NotLoading(true), LoadState.NotLoading(true))
        val pages = MutableStateFlow(PagingData.from(rows(FeedQuery(), 1, 2, 3), loaded))
        rule.mainClock.autoAdvance = false
        rule.setScreen { Moving { Screen(pages.collectAsLazyPagingItems()) } }
        rule.mainClock.advanceTimeBy(3_000)
        rule.runOnIdle { pages.value = PagingData.from(rows(FeedQuery(text = "number"), 2, 3), loaded) }
        var frames = 0
        while (rule.onAllNodesWithText(card(1).title).fetchSemanticsNodes().isNotEmpty() && frames++ < 60) rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        val early = rule.onNodeWithText(card(2).title).getUnclippedBoundsInRoot().top
        rule.mainClock.advanceTimeBy(3_000)
        val settled = rule.onNodeWithText(card(2).title).getUnclippedBoundsInRoot().top

        // A row may rise a little as it appears. It must not cross the list from below the card that led it.
        val travelled = early - settled
        assertTrue(travelled <= 33.dp && travelled >= -33.dp, "story 2 travelled $travelled")
    }
}
