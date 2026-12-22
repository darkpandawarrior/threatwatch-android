package io.github.darkpandawarrior.threatwatch.feature.feed

import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals

/** Process death for real: the saved state goes through a Parcel, so every value must survive being written out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedStateRestoreTest {
    private fun viewModel(saved: SavedStateHandle) = FeedViewModel(FakeNewsRepository(), FakeFeedCacheStatus(), saved, FakeLiveCheck(), FakeInsightRepository())

    private fun throughAParcel(bundle: Bundle): Bundle {
        val parcel = Parcel.obtain()
        parcel.writeBundle(bundle)
        val bytes = parcel.marshall()
        parcel.recycle()
        val read = Parcel.obtain()
        read.unmarshall(bytes, 0, bytes.size)
        read.setDataPosition(0)
        return requireNotNull(read.readBundle(javaClass.classLoader)).also { read.recycle() }
    }

    private fun restored(saved: SavedStateHandle): FeedViewModel =
        viewModel(SavedStateHandle.createHandle(throughAParcel(saved.savedStateProvider().saveState()), null))

    @Test
    fun `filters, collapsed days and the open picker survive`() {
        val saved = SavedStateHandle()
        val filters =
            FeedFilters(
                ransomware = true,
                tlp = setOf(Tlp.Amber, Tlp.Red),
                confidence = setOf(Confidence.High),
                published = PublishedRange.Within(Duration.ofDays(7)),
                entities = SubscriptionFilters().with(FilterField.Actors, listOf("Qilin")),
            )
        val vm = viewModel(saved)
        vm.onFiltersChange(filters)
        vm.onToggleDay(LocalDate.of(2026, 12, 21))
        vm.onToggleDay(LocalDate.of(2026, 12, 19))
        vm.onPicker(PickerEvent.Open(FilterField.Tools))
        vm.onPicker(PickerEvent.Query("mimi"))

        val back = restored(saved)

        assertEquals(filters, back.filters.value)
        assertEquals(setOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 19)), back.collapsedDays.value)
        assertEquals(FilterField.Tools, back.pickerField.value)
        assertEquals("mimi", back.pickerQuery.value)
    }

    @Test
    fun `fixed dates and an emptied set of days survive too`() {
        val saved = SavedStateHandle()
        val filters = FeedFilters(published = PublishedRange.Between(from = Instant.parse("2026-12-01T00:00:00Z")))
        val vm = viewModel(saved)
        vm.onFiltersChange(filters)
        vm.onToggleDay(LocalDate.of(2026, 12, 21))
        vm.onToggleDay(LocalDate.of(2026, 12, 21))

        val back = restored(saved)

        assertEquals(filters, back.filters.value)
        assertEquals(emptySet(), back.collapsedDays.value)
    }
}
