package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.insight.FieldMatch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.MatchResult
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import io.github.darkpandawarrior.threatwatch.core.security.DefaultSecurityPolicy
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

class StoryDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val repo = FakeNewsRepository()

    private val subs = StorySubscriptions()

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

    private var sectionReads = 0
    private val news =
        object : NewsRepository by repo {
            override suspend fun sections(): Outcome<List<Section>> = repo.sections().also { sectionReads++ }
        }

    private fun watched(
        filters: SubscriptionFilters,
        paused: Boolean = false,
    ): StoryDetailViewModel {
        subs.fake.list.value = listOf(subscription("sub-7", name = "Watch", filters = filters, isPaused = paused))
        subs.result = Outcome.Success(story("k1"))
        return StoryDetailViewModel(news, subs, DefaultSecurityPolicy(), SavedStateHandle(mapOf("activityKey" to "k1", "subscriptionId" to "sub-7")))
    }

    private fun filters(vararg fields: Pair<FilterField, String>) =
        fields.fold(SubscriptionFilters()) { all, (field, value) -> all.with(field, listOf(value)) }

    @Test
    fun `the story is checked against the subscription's filters`() = runTest {
        val vm = watched(filters(FilterField.Actors to "qilin"))
        advanceUntilIdle()
        assertEquals(
            WhyMatched.Checked("sub-7", "Watch", false, MatchResult.Fits(listOf(FieldMatch(FilterField.Actors, listOf("Qilin"))))),
            vm.why.value,
        )
        assertEquals(0, sectionReads, "no category in use, so no sections request")
    }

    @Test
    fun `a category is checked by the section's label`() = runTest {
        repo.sectionsResults = ArrayDeque(listOf(Outcome.Success(listOf(Section("ransomware_activity", "Ransomware")))))
        val vm = watched(filters(FilterField.Categories to "ransomware_activity"))
        advanceUntilIdle()
        assertEquals(
            MatchResult.Fits(listOf(FieldMatch(FilterField.Categories, listOf("Ransomware")))),
            (vm.why.value as WhyMatched.Checked).result,
        )
        assertEquals(1, sectionReads)
    }

    @Test
    fun `a category is unknown when the sections cannot be read`() = runTest {
        repo.sectionsResults = ArrayDeque(listOf(Outcome.Failure(DataError.Network.Timeout)))
        val vm = watched(filters(FilterField.Categories to "ransomware_activity"))
        advanceUntilIdle()
        assertEquals(MatchResult.Unknown(emptyList()), (vm.why.value as WhyMatched.Checked).result)
    }

    @Test
    fun `the lookup never holds the story back`() = runTest {
        val answer = CompletableDeferred<Unit>()
        subs.fake.gates["get"] = answer
        val vm = watched(filters(FilterField.Actors to "Qilin"))
        advanceUntilIdle()
        assertEquals(StoryDetailState.Loaded(story("k1")), vm.state.value)
        assertEquals(null, vm.why.value)
        answer.complete(Unit)
        advanceUntilIdle()
        assertEquals("Watch", (vm.why.value as WhyMatched.Checked).name)
    }

    @Test
    fun `pausing or deleting the subscription updates the line`() = runTest {
        val vm = watched(filters(FilterField.Actors to "Qilin"))
        advanceUntilIdle()
        subs.fake.list.value = subs.fake.list.value.map { it.copy(isPaused = true) }
        advanceUntilIdle()
        assertEquals(true, (vm.why.value as WhyMatched.Checked).paused)
        subs.fake.list.value = emptyList()
        advanceUntilIdle()
        assertEquals(WhyMatched.Unavailable, vm.why.value)
    }

    @Test
    fun `a subscription that is not found is said to be unavailable`() = runTest {
        subs.result = Outcome.Success(story("k1"))
        val vm = viewModel("subscriptionId" to "gone")
        advanceUntilIdle()
        assertEquals(WhyMatched.Unavailable, vm.why.value)
    }

    @Test
    fun `a subscription that cannot be read says nothing`() = runTest {
        subs.fake.getResult = { Outcome.Failure(DataError.Network.Timeout) }
        val vm = watched(filters(FilterField.Actors to "Qilin"))
        advanceUntilIdle()
        assertEquals(null, vm.why.value)
    }

    @Test
    fun `a subscription without filters says nothing`() = runTest {
        val vm = watched(SubscriptionFilters())
        advanceUntilIdle()
        assertEquals(null, vm.why.value)
    }

    @Test
    fun `a story from the feed asks about no subscription`() = runTest {
        repo.storyResults.add(Outcome.Success(story("k1")))
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(null, vm.why.value)
        assertEquals(emptyList(), subs.fake.getCalls)
    }
}
