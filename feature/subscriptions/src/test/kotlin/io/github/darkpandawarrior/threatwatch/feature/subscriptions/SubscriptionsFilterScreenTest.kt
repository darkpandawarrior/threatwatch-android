package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException
import java.time.Instant
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class SubscriptionsFilterScreenTest {
    @get:Rule val rule = createComposeRule()

    private val now = Instant.parse("2026-12-22T09:00:00Z")
    private val subs =
        listOf(
            subscription("a", "Qilin watch"),
            subscription("b", "Healthcare weekly", isPaused = true),
            subscription("c", "Zero-days"),
        )

    private var controls by mutableStateOf(ListControls())

    @Composable
    private fun Screen(
        items: LazyPagingItems<Subscription>,
        pauseStates: Map<String, PauseUiState> = emptyMap(),
        onPausedChange: (String, Boolean) -> Unit = { _, _ -> },
    ) = SubscriptionsScreen(
        items = items,
        pauseStates = pauseStates,
        shakes = emptyMap(),
        now = now,
        snackbar = remember { SnackbarHostState() },
        onOpen = {},
        onCreate = {},
        onPausedChange = onPausedChange,
        onDelete = {},
        controls = controls,
        onFilter = { controls = ListControls(it, controls.order) },
        onOrder = { controls = ListControls(controls.filter, it) },
        categoryLabels = mapOf("ransomware" to "Ransomware Activity"),
    )

    @Test
    fun theChipsCarryCountsAndNarrowTheList() {
        val host = rule.setScreen { Screen(pagingItemsOf(subs)) }
        rule.waitForIdle()
        rule.onNodeWithText("All 3").assertIsSelected()
        rule.onNodeWithText("Paused 1").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Paused 1").assertIsSelected()
        rule.onNodeWithText("Healthcare weekly").assertIsDisplayed()
        rule.onNodeWithText("Qilin watch").assertDoesNotExist()
        rule.captureVariants(host, "subs_filtered")
    }

    @Test
    fun aRowPausedUnderTheActiveFilterStaysUnderTheFinger() {
        var pauses by mutableStateOf(emptyMap<String, PauseUiState>())
        controls = ListControls(SubscriptionFilter.Active)
        rule.setScreen {
            Screen(pagingItemsOf(subs), pauses) { id, paused ->
                // What the ViewModel does with a tap: hold the old position, move the switch.
                controls = controls.copy(held = controls.held + (id to !paused))
                pauses = pauses + (id to PauseUiState(desired = paused, confirmed = !paused, syncing = true))
            }
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Alerts for Qilin watch").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Qilin watch").assertIsDisplayed()
        rule.onNodeWithText("Active 1").assertIsDisplayed()
        rule.onNodeWithText("Paused 2").assertExists()
    }

    @Test
    fun theOrderMenuReordersTheRows() {
        rule.setScreen { Screen(pagingItemsOf(subs)) }
        rule.waitForIdle()
        rule.onNodeWithText("Sort: Newest").performClick()
        rule.onNodeWithText("Name").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Sort: Name").assertIsDisplayed()
        val top = { name: String -> rule.onNodeWithText(name).fetchSemanticsNode().positionInRoot.y }
        assert(top("Healthcare weekly") < top("Qilin watch"))
    }

    @Test
    fun anEmptyFilterSaysSoAndOffersTheWayBack() {
        controls = ListControls(SubscriptionFilter.DueSoon)
        rule.setScreen { Screen(pagingItemsOf(subs)) }
        rule.waitForIdle()
        rule.onNodeWithText("Nothing is due in the next 24 hours").assertIsDisplayed()
        rule.onNodeWithText("Show all").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Qilin watch").assertIsDisplayed()
    }

    @Test
    fun aFailedLaterPageSaysWhatTheCountsCover() {
        rule.setScreen { Screen(pagingItemsOf(subs, append = LoadState.Error(IOException("down")))) }
        rule.waitForIdle()
        rule.onNodeWithText("Counts and order cover only the 3 that loaded.").assertIsDisplayed()
    }

    @Test
    fun everyPageIsLoadedSoTheCountsCoverTheWholeList() {
        val all = List(TOTAL) { subscription("s$it", "Sub $it", isPaused = it == TOTAL - 1) }
        val pager = Pager(PagingConfig(pageSize = PAGE, initialLoadSize = PAGE, enablePlaceholders = false)) { ListSource(all) }
        rule.setScreen {
            val flow = remember { pager.flow }
            Screen(flow.collectAsLazyPagingItems())
        }
        rule.waitUntil(TIMEOUT_MS) { rule.onAllNodesWithTextCount("All $TOTAL") == 1 }
        rule.onNodeWithText("Paused 1").assertExists()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size

    private class ListSource(private val all: List<Subscription>) : PagingSource<Int, Subscription>() {
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Subscription> {
            val from = params.key ?: 0
            val page = all.drop(from).take(params.loadSize)
            return LoadResult.Page(page, prevKey = null, nextKey = (from + page.size).takeIf { it < all.size })
        }

        override fun getRefreshKey(state: PagingState<Int, Subscription>): Int? = null
    }

    private companion object {
        const val PAGE = 20
        const val TOTAL = 90
        const val TIMEOUT_MS = 5_000L
    }
}
