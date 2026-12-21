package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant

val T0: Instant = Instant.parse("2026-12-22T09:00:00Z")

/** A ticker the test turns by hand: set [now] and every collector sees the new minute. */
class FakeMinuteTicker(start: Instant = T0) : MinuteTicker {
    val now = MutableStateFlow(start)

    override fun ticks(): Flow<Instant> = now
}

/**
 * Puts [viewModel] in a real `ViewModelStore` so a test can clear it the way the framework does when the screen is
 * gone (`onCleared` is protected, and calling it directly would not prove the framework path).
 */
class ClearableStore<T : ViewModel>(private val viewModel: T) {
    private val store = ViewModelStore()

    init {
        @Suppress("UNCHECKED_CAST")
        val factory = object : ViewModelProvider.Factory {
            override fun <V : ViewModel> create(modelClass: Class<V>): V = viewModel as V
        }
        ViewModelProvider(store, factory)[viewModel.javaClass]
    }

    fun clear() = store.clear()
}
