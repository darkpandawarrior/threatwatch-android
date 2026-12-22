package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.map
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/** The one delete waiting out its undo window. */
data class PendingDelete(val id: String, val name: String)

/** What the list screen shows besides the paged rows. The rows themselves stay out of it (paging dual-flow rule). */
data class SubscriptionsUiState(
    /** Drives the Indefinite undo snackbar: shown while non-null, dismissed by the ViewModel when the window closes. */
    val pending: PendingDelete? = null,
    /** Per row, how many times its pause failed. A rising number is what makes a row shake. */
    val shakes: Map<String, Int> = emptyMap(),
)

/** One-shot things the screen turns into a snackbar and a haptic. */
sealed interface SubscriptionsEvent {
    /** The pause or resume of [id] was rejected and its switch snapped back. [wantedPaused] is what the user asked for. */
    data class PauseFailed(
        val id: String,
        val name: String,
        val wantedPaused: Boolean,
    ) : SubscriptionsEvent

    /** The delete could not be committed; the row is back. */
    data class DeleteFailed(
        val name: String,
        val error: DataError,
    ) : SubscriptionsEvent
}

/**
 * The list screen's state.
 *
 * Pause is delegated: a tap calls [SubscriptionControls.setPaused] and the switch draws `pauseStates[id]`.
 * This ViewModel is the ONLY collector of `pauseEvents` (a single-consumer channel).
 *
 * Delete hides the row at once and opens one undo window ([UNDO_WINDOW_MS], or longer when the system asks). The window closes, and the
 * delete is committed through [SubscriptionControls.delete], on: timeout, the next delete (the earlier one
 * commits first), or the ViewModel clearing ([SubscriptionControls.deleteDetached], because this scope is gone).
 * Undo closes it with no request at all. The snackbar is a function of [SubscriptionsUiState.pending], so it can
 * never outlive the window.
 */
@HiltViewModel
class SubscriptionsViewModel
    @Inject
    constructor(
        private val repository: SubscriptionRepository,
        private val controls: SubscriptionControls,
        private val labels: CategoryLabels,
        ticker: MinuteTicker,
        savedState: SavedStateHandle,
        check: LiveCheck,
    ) : ViewModel() {
        /** When the live check last got an answer, and how many finds it has made. */
        val live: StateFlow<LiveState> = check.state

        private val _ui = MutableStateFlow(SubscriptionsUiState())
        val ui: StateFlow<SubscriptionsUiState> = _ui.asStateFlow()

        private val _events = Channel<SubscriptionsEvent>(Channel.BUFFERED)

        // Judged as it is handed to the screen, not as it arrived: the list may not be in front then, and by the time it
        // is, the detail may have told the user or a retry may have worked.
        val events: Flow<SubscriptionsEvent> = _events.receiveAsFlow().filter { tell(it) }

        /** Ids whose row is hidden: the one in its undo window and any delete being committed. */
        private val hidden = MutableStateFlow<Set<String>>(emptySet())

        /** Subscriptions seen on their way to the screen, for a name and "is it still listed". */
        private val known = ConcurrentHashMap<String, Subscription>()

        private var undoTimer: Job? = null

        private val filter = savedState.getMutableStateFlow(KEY_FILTER, SubscriptionFilter.All)
        private val order = savedState.getMutableStateFlow(KEY_ORDER, SubscriptionOrder.Newest)

        /** See [ListControls.held]. Not saved: after process death the list is read from the server again. */
        private val held = MutableStateFlow<Map<String, Boolean>>(emptyMap())

        val listControls: StateFlow<ListControls> =
            combine(filter, order, held, ::ListControls)
                .stateIn(viewModelScope, SharingStarted.Eagerly, ListControls(filter.value, order.value))

        val pauseStates: StateFlow<Map<String, PauseUiState>> = controls.pauseStates

        /** The current time, once a minute while someone watches (drives the countdown text). */
        val now: StateFlow<Instant> =
            ticker.ticks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), Instant.now())

        /**
         * The paged list minus hidden rows. Cached BEFORE the filter, so hiding or restoring a row re-filters the
         * cached pages instead of refetching them.
         */
        val subscriptions: Flow<PagingData<Subscription>> =
            combine(
                repository.subscriptions().map { data -> data.map { it.also { s -> known[s.id] = s } } }.cachedIn(viewModelScope),
                hidden,
            ) { data, ids -> if (ids.isEmpty()) data else data.filter { it.id !in ids } }

        private val _categoryLabels = MutableStateFlow<Map<String, String>>(emptyMap())

        /** The names behind category ids, so a row reads as words. */
        val categoryLabels: StateFlow<Map<String, String>> = _categoryLabels.asStateFlow()

        init {
            viewModelScope.launch { _categoryLabels.value = labels.get() }
            viewModelScope.launch {
                controls.pauseEvents.collect { event ->
                    when (event) {
                        is PauseEvent.Failed -> onPauseFailed(event)
                    }
                }
            }
        }

        /** The list is on screen, or a minute has passed on it: a next run that has gone by is read again. */
        fun onShown(at: Instant) {
            viewModelScope.launch { repository.refreshDue(at) }
        }

        fun onTogglePause(
            id: String,
            paused: Boolean,
        ) {
            // The position before the first tap; later taps in the same run must not overwrite it.
            held.update { if (id in it) it else it + (id to !paused) }
            controls.setPaused(id, paused)
        }

        fun onFilter(value: SubscriptionFilter) {
            held.value = emptyMap()
            filter.value = value
        }

        fun onOrder(value: SubscriptionOrder) {
            held.value = emptyMap()
            order.value = value
        }

        /** A pull to refresh: rows that no longer match may leave now. */
        fun onRefresh() {
            held.value = emptyMap()
        }

        /** [windowMillis] is how long Undo stays: the screen passes what the accessibility settings ask for. */
        fun onDelete(
            id: String,
            windowMillis: Long = UNDO_WINDOW_MS,
        ) {
            commitPending() // one undoable delete at a time: the earlier one commits first
            val name = known[id]?.name.orEmpty()
            hidden.update { it + id }
            _ui.update { it.copy(pending = PendingDelete(id, name)) }
            undoTimer =
                viewModelScope.launch {
                    delay(windowMillis)
                    commitPending()
                }
        }

        /** Closes the window with the row back and no request sent. */
        fun onUndo() {
            val pending = _ui.value.pending ?: return
            undoTimer?.cancel()
            undoTimer = null
            hidden.update { it - pending.id }
            _ui.update { it.copy(pending = null) }
        }

        private fun commitPending() {
            val pending = _ui.value.pending ?: return
            undoTimer?.cancel()
            undoTimer = null
            _ui.update { it.copy(pending = null) }
            viewModelScope.launch {
                // Stays hidden on success (the list refetches without it); only a failure brings the row back.
                when (val result = controls.delete(pending.id)) {
                    is Outcome.Success -> known.remove(pending.id)
                    is Outcome.Failure -> {
                        hidden.update { it - pending.id }
                        _events.send(SubscriptionsEvent.DeleteFailed(pending.name, result.error))
                    }
                }
            }
        }

        private suspend fun onPauseFailed(event: PauseEvent.Failed) {
            val listed = known[event.id] ?: return
            if (event.id in hidden.value) return // the row is gone: nothing to shake, nobody to tell
            val wantedPaused = controls.pauseStates.value[event.id]?.desired?.not() ?: !listed.isPaused
            _events.send(SubscriptionsEvent.PauseFailed(event.id, listed.name, wantedPaused))
        }

        /** Whether the list should still say this. Saying so takes the failure, and shakes its row. */
        private fun tell(event: SubscriptionsEvent): Boolean {
            if (event !is SubscriptionsEvent.PauseFailed) return true
            val state = controls.pauseStates.value[event.id]
            if (state?.lastError == null || state.reported || event.id in hidden.value) return false
            controls.markFailureReported(event.id)
            _ui.update { it.copy(shakes = it.shakes + (event.id to ((it.shakes[event.id] ?: 0) + 1))) }
            return true
        }

        override fun onCleared() {
            // The window is still open and this scope is ending: hand the delete to the application scope.
            _ui.value.pending?.let { controls.deleteDetached(it.id) }
        }

        companion object {
            const val UNDO_WINDOW_MS = 5_000L
            private const val STOP_TIMEOUT_MS = 5_000L
            private const val KEY_FILTER = "list_filter"
            private const val KEY_ORDER = "list_order"
        }
    }
