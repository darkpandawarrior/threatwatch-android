package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** The matches list past its first page: it says it is loading, says when it could not, and asks again. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class MatchesAppendTest {
    @get:Rule val rule = createComposeRule()

    private val now = Instant.parse("2026-12-22T09:00:00Z")
    private val secondPage = CompletableDeferred<Unit>()
    private var failures = 1

    private inner class Source : PagingSource<Int, StoryCard>() {
        override fun getRefreshKey(state: PagingState<Int, StoryCard>): Int? = null

        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, StoryCard> {
            val offset = params.key ?: 0
            if (offset > 0) {
                secondPage.await()
                if (failures-- > 0) return LoadResult.Error(DataException(DataError.Network.Timeout))
            }
            val cards = (offset until offset + 2).map { StoryCard("k$it", "Story number $it", "", now, "Ransomware", 4) }
            return LoadResult.Page(cards, null, if (offset == 0) 2 else null)
        }
    }

    @Test
    fun `a later page shows that it is loading, then that it failed, and Try again loads it`() {
        val pager = Pager(PagingConfig(pageSize = 2, initialLoadSize = 2, enablePlaceholders = false)) { Source() }
        rule.setScreen {
            val matches = pager.flow.collectAsLazyPagingItems()
            SubscriptionDetailScreen(
                state = DetailState.Content(subscription("s1", "Qilin watch"), MatchesLoad.Loaded),
                pause = null,
                now = now,
                matches = matches,
                onBack = {},
                onEdit = {},
                onPausedChange = {},
                onRetry = {},
                onRetryMatches = {},
                onOpenStory = {},
                matchCount = 4,
            )
        }
        rule.waitForIdle()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Story number 1"))
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))

        secondPage.complete(Unit)
        rule.waitForIdle()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Try again"))
        rule.onNodeWithText("Try again").assertIsDisplayed()

        rule.onNodeWithText("Try again").performClick()
        rule.waitForIdle()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Story number 3"))
        rule.onNodeWithText("Story number 3").assertIsDisplayed()
    }
}
