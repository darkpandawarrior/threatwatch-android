package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AlertsState {
    data object Loading : AlertsState

    /**
     * [matches] holds at most 200 stories (the server caps a window); [isPartial] is true when the window matched
     * more than that, which the header says out loud ("showing 200 of 250") instead of implying completeness.
     */
    data class Loaded(val matches: WindowMatches) : AlertsState {
        val shown: Int get() = matches.stories.size
        val total: Int get() = matches.window.matchedCount
        val isPartial: Boolean get() = shown < total
    }

    data class Failed(val error: DataError) : AlertsState {
        /** A window that no longer exists will not come back: no retry is offered. */
        val canRetry: Boolean get() = error != DataError.NotFound
    }
}

/**
 * Loads one push window with all its matches (the repository pages through them), and reloads on [retry].
 * Opened from a notification, so it is deliberately self-contained: it needs only the two ids in the route.
 */
@HiltViewModel
class AlertsViewModel
    @Inject
    constructor(
        private val repository: SubscriptionRepository,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        val subscriptionId: String = checkNotNull(savedState.get<String>(AlertsRoute.Args.SUBSCRIPTION_ID)) { "AlertsRoute.subscriptionId missing" }
        val windowId: String = checkNotNull(savedState.get<String>(AlertsRoute.Args.WINDOW_ID)) { "AlertsRoute.windowId missing" }

        private val _state = MutableStateFlow<AlertsState>(AlertsState.Loading)
        val state: StateFlow<AlertsState> = _state.asStateFlow()

        init {
            load()
        }

        fun retry() {
            if ((_state.value as? AlertsState.Failed)?.canRetry == false) return
            load()
        }

        private fun load() {
            _state.value = AlertsState.Loading
            viewModelScope.launch {
                _state.value =
                    when (val result = repository.windowMatches(subscriptionId, windowId)) {
                        is Outcome.Success -> AlertsState.Loaded(result.value)
                        is Outcome.Failure -> AlertsState.Failed(result.error)
                    }
            }
        }
    }
