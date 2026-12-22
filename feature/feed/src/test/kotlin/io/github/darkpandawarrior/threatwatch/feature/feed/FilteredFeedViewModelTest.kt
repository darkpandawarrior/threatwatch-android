package io.github.darkpandawarrior.threatwatch.feature.feed

import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FeedFiltersCodec
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The view model behind [FilteredFeedRoute]. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilteredFeedViewModelTest {
    private val repo = FakeNewsRepository().apply { feedStories = { listOf(card("a"), card("b")) } }
    private val qilin = FeedFilters(entities = SubscriptionFilters().with(FilterField.Actors, listOf("Qilin")))

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun route(filters: FeedFilters) = SavedStateHandle(mapOf("encodedFilters" to FeedFiltersCodec.encode(filters)))

    private fun viewModel(saved: SavedStateHandle) = FeedViewModel(repo, FakeFeedCacheStatus(), saved, FakeLiveCheck(), FakeInsightRepository())

    private fun TestScope.collect(vm: FeedViewModel) = backgroundScope.launch { vm.feed.collect() }

    private fun restored(saved: SavedStateHandle): SavedStateHandle {
        val parcel = Parcel.obtain()
        parcel.writeBundle(saved.savedStateProvider().saveState())
        parcel.setDataPosition(0)
        val bundle: Bundle = requireNotNull(parcel.readBundle(javaClass.classLoader))
        parcel.recycle()
        return SavedStateHandle.createHandle(bundle, null)
    }

    @Test
    fun `the route's filters are asked for and the list counts itself`() = runTest {
        val vm = viewModel(route(qilin))
        collect(vm)
        advanceUntilIdle()

        assertEquals(qilin, vm.filters.value)
        assertEquals(listOf(qilin), repo.feedCalls.map { it.filters })
        assertEquals(2, vm.total.value)
        assertNull(repo.feedTotal.value, "the main feed's total is left alone")
        assertFalse(vm.unreadableRoute)
    }

    @Test
    fun `an edit made on the screen wins over the route after process death`() = runTest {
        val saved = route(qilin)
        val edited = qilin.copy(ransomware = true)
        viewModel(saved).onFiltersChange(edited)

        assertEquals(edited, viewModel(restored(saved)).filters.value)
    }

    @Test
    fun `removing the last filter does not fetch the whole feed`() = runTest {
        val vm = viewModel(route(qilin))
        collect(vm)
        advanceUntilIdle()
        vm.onFiltersChange(FeedFilters())
        advanceUntilIdle()

        assertEquals(listOf(qilin), repo.feedCalls.map { it.filters })
    }

    @Test
    fun `a route that cannot be read is flagged and asks nothing`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("encodedFilters" to "{\"tlp\":[\"Purple\"]}")))
        collect(vm)
        advanceUntilIdle()

        assertTrue(vm.unreadableRoute)
        assertEquals(emptyList(), repo.feedCalls)
    }

    @Test
    fun `the main feed still reports through the shared total`() = runTest {
        val vm = viewModel(SavedStateHandle())
        collect(vm)
        advanceUntilIdle()

        assertEquals(2, repo.feedTotal.value)
        assertEquals(2, vm.total.value)
        assertFalse(vm.unreadableRoute)
    }
}
