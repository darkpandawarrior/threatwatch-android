package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.ExportFormat
import io.github.darkpandawarrior.threatwatch.core.model.ExportSink
import io.github.darkpandawarrior.threatwatch.core.model.ExportState
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.security.export.ExportSession
import io.github.darkpandawarrior.threatwatch.core.security.export.readForExport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

sealed interface AlertsState {
    data object Loading : AlertsState

    /**
     * [matches] holds at most 200 stories (the server caps a window); [isPartial] is true when the window matched
     * more than that, which the header says out loud ("showing 200 of 250") instead of implying completeness.
     */
    data class Loaded(
        val matches: WindowMatches,
        /** When this was loaded: every age and countdown on screen is measured from here. */
        val now: Instant,
    ) : AlertsState {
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
 * The subscription's name is read beside the stories and never holds them back.
 */
@HiltViewModel
class AlertsViewModel
    @Inject
    constructor(
        private val repository: SubscriptionRepository,
        private val news: NewsRepository,
        savedState: SavedStateHandle,
        private val clock: Clock = Clock.systemUTC(),
    ) : ViewModel() {
        val subscriptionId: String = checkNotNull(savedState.get<String>(AlertsRoute.Args.SUBSCRIPTION_ID)) { "AlertsRoute.subscriptionId missing" }
        val windowId: String = checkNotNull(savedState.get<String>(AlertsRoute.Args.WINDOW_ID)) { "AlertsRoute.windowId missing" }

        private val _state = MutableStateFlow<AlertsState>(AlertsState.Loading)
        val state: StateFlow<AlertsState> = _state.asStateFlow()

        private val name = MutableStateFlow<String?>(null)

        /** The subscription's name, null until it is known (or when it cannot be read). */
        val subscriptionName: StateFlow<String?> = name.asStateFlow()

        private val closed = savedState.getMutableStateFlow(KEY_CLOSED, arrayListOf<String>())

        /** Categories whose section is collapsed. All start open. */
        val collapsed: StateFlow<List<String>> = closed.asStateFlow()

        private val export = ExportSession()

        /** Null while nothing is being exported. */
        val exportState: StateFlow<ExportState?> = export.state

        fun openExport() {
            val loaded = _state.value as? AlertsState.Loaded ?: return
            export.open(viewModelScope, loaded.matches.stories.map { it.activityKey }, loaded.total) {
                readForExport(repository, news, subscriptionId, it)
            }
        }

        fun saveExport(
            format: ExportFormat,
            sink: ExportSink,
        ) = export.save(viewModelScope, format, sink)

        fun dismissExport() = export.dismiss()

        init {
            load()
            // A rename saved from the subscription screen above this one shows on the way back.
            viewModelScope.launch {
                repository.observe(subscriptionId).filterNotNull().collect { name.value = it.name }
            }
        }

        fun onExpandedChange(
            section: String,
            expanded: Boolean,
        ) {
            closed.value = ArrayList(if (expanded) closed.value - section else (closed.value - section) + section)
        }

        fun retry() {
            if ((_state.value as? AlertsState.Failed)?.canRetry == false) return
            load()
        }

        private fun load() {
            _state.value = AlertsState.Loading
            if (name.value == null) {
                viewModelScope.launch {
                    (repository.get(subscriptionId) as? Outcome.Success)?.let { name.value = it.value.name }
                }
            }
            viewModelScope.launch {
                _state.value =
                    when (val result = repository.windowMatches(subscriptionId, windowId)) {
                        is Outcome.Success -> AlertsState.Loaded(result.value, clock.instant().truncatedTo(ChronoUnit.SECONDS))
                        is Outcome.Failure -> AlertsState.Failed(result.error)
                    }
            }
        }

        private companion object {
            const val KEY_CLOSED = "collapsed_sections"
        }
    }
