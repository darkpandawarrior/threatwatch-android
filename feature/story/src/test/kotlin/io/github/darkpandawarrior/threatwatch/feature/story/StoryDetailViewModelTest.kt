package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionMatches
import io.github.darkpandawarrior.threatwatch.core.security.DefaultSecurityPolicy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

class StoryDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val repo = FakeNewsRepository()

    private val subs = FakeSubscriptionMatches()

    private fun viewModel(vararg args: Pair<String, Any?>) =
        StoryDetailViewModel(repo, subs, DefaultSecurityPolicy(), SavedStateHandle(mapOf("activityKey" to "k1", "title" to "From the card") + args))

    @Test
    fun `loading becomes success and the card's title is available meanwhile`() = runTest {
        repo.storyResults.add(Outcome.Success(story("k1")))
        val vm = viewModel()
        assertEquals("From the card", vm.hintTitle)
        vm.state.test {
            assertEquals(StoryDetailState.Loading, awaitItem())
            assertEquals(StoryDetailState.Loaded(story("k1")), awaitItem())
        }
    }

    @Test
    fun `an error can be retried into success`() = runTest {
        repo.storyResults.add(Outcome.Failure(DataError.Network.Timeout))
        repo.storyResults.add(Outcome.Success(story("k1")))
        val vm = viewModel()
        vm.state.test {
            assertEquals(StoryDetailState.Loading, awaitItem())
            assertEquals(StoryDetailState.Failed(DataError.Network.Timeout), awaitItem())
            vm.load()
            assertEquals(StoryDetailState.Loading, awaitItem())
            assertEquals(StoryDetailState.Loaded(story("k1")), awaitItem())
        }
        assertEquals(2, repo.storyCalls)
    }

    @Test
    fun `opened from a subscription it loads the match, not the feed story`() = runTest {
        subs.result = Outcome.Success(story("k1").copy(title = "Matched"))
        val vm = viewModel("subscriptionId" to "sub-7")
        vm.state.test {
            assertEquals(StoryDetailState.Loading, awaitItem())
            assertEquals("Matched", (awaitItem() as StoryDetailState.Loaded).story.title)
        }
        assertEquals(listOf("sub-7" to "k1"), subs.calls)
        assertEquals(0, repo.storyCalls, "the plain feed endpoint is not used")
    }

    @Test
    fun `without a subscription the feed story is loaded`() = runTest {
        repo.storyResults.add(Outcome.Success(story("k1")))
        viewModel().state.test {
            awaitItem()
            awaitItem()
        }
        assertEquals(emptyList(), subs.calls)
    }

    @Test
    fun `an unknown story is a not-found failure`() = runTest {
        val vm = viewModel()
        vm.state.test {
            assertEquals(StoryDetailState.Loading, awaitItem())
            assertEquals(StoryDetailState.Failed(DataError.NotFound), awaitItem())
        }
    }

    @Test
    fun `a story starts with everything open, and folded sections are written to saved state`() {
        val saved = SavedStateHandle(mapOf("activityKey" to "k1"))
        val first = StoryDetailViewModel(repo, subs, DefaultSecurityPolicy(), saved)
        assertEquals(emptySet(), first.collapsed.value)
        first.setCollapsed(setOf("Summary"))
        assertEquals(setOf("Summary"), StoryDetailViewModel(repo, subs, DefaultSecurityPolicy(), saved).collapsed.value)
    }

    @Test
    fun `a story the subscription no longer matches is loaded from the feed`() = runTest {
        repo.storyResults.add(Outcome.Success(story("k1")))
        subs.result = Outcome.Failure(DataError.NotFound)
        val vm = viewModel("subscriptionId" to "sub-7")
        advanceUntilIdle()
        assertEquals(StoryDetailState.Loaded(story("k1")), vm.state.value)
        assertEquals(listOf("sub-7" to "k1"), subs.calls)
    }

    @Test
    fun `any other failure of the match stays a failure`() = runTest {
        repo.storyResults.add(Outcome.Success(story("k1")))
        subs.result = Outcome.Failure(DataError.Network.Server(500))
        val vm = viewModel("subscriptionId" to "sub-7")
        advanceUntilIdle()
        assertEquals(StoryDetailState.Failed(DataError.Network.Server(500)), vm.state.value)
        assertEquals(0, repo.storyCalls)
    }
}
