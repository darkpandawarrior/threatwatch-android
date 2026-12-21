package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.story
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

class StoryDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val repo = FakeNewsRepository()

    private fun viewModel() = StoryDetailViewModel(repo, SavedStateHandle(mapOf("key" to "k1", "title" to "From the card")))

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
    fun `an unknown story is a not-found failure`() = runTest {
        val vm = viewModel()
        vm.state.test {
            assertEquals(StoryDetailState.Loading, awaitItem())
            assertEquals(StoryDetailState.Failed(DataError.NotFound), awaitItem())
        }
    }
}
