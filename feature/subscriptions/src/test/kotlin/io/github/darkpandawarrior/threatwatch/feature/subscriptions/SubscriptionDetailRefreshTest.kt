package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

/** The editor saves while this screen waits underneath it: what it shows has to follow the write. */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionDetailRefreshTest {
    @get:Rule val main = MainDispatcherRule()

    private val sub = subscription("s1", name = "Qilin watch")
    private val repo = FakeSubscriptionRepository().apply { list.value = listOf(sub) }

    private fun viewModel() =
        SubscriptionDetailViewModel(
            repo,
            FakeSubscriptionControls(),
            CategoryLabels(FakeNewsRepository()),
            FakeMinuteTicker(),
            SavedStateHandle(mapOf(SubscriptionDetailRoute.Args.ID to "s1")),
            FakeNewsRepository(),
            FakeInsightRepository(),
        )

    @Test
    fun `a saved edit shows at once, and the matches reload only when the filters changed`() =
        runTest {
            val vm = viewModel()
            runCurrent()
            vm.onMatchesState(MatchesLoad.Loaded)

            val renamed = sub.copy(name = "Akira watch")
            repo.list.value = listOf(renamed)
            runCurrent()
            assertEquals(DetailState.Content(renamed, MatchesLoad.Loaded), vm.state.value)
            assertEquals(1, repo.matchesCalls.size, "a rename does not change what matches")

            val refiltered = renamed.copy(filters = renamed.filters.with(FilterField.Categories, listOf("incidents_and_breaches")))
            repo.list.value = listOf(refiltered)
            runCurrent()
            assertEquals(refiltered, (vm.state.value as DetailState.Content).subscription)
            assertEquals(2, repo.matchesCalls.size, "new filters, new preview")
        }
}
