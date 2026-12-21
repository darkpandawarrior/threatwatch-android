package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the pause switch for one subscription should show. The UI draws [desired] (the user's last tap,
 * instantly); [confirmed] is the last value the server acknowledged; [syncing] is true while a request is
 * pending or in flight.
 */
data class PauseUiState(
    val desired: Boolean,
    val confirmed: Boolean,
    val syncing: Boolean,
    val lastError: DataError? = null,
)

sealed interface PauseEvent {
    /** The user's final choice for [id] was rejected and the switch has snapped back: shake it, show a snackbar. */
    data class Failed(
        val id: String,
        val error: DataError? = null,
    ) : PauseEvent
}

/**
 * Optimistic pause and resume that survives rapid tapping.
 *
 * [setPaused] only records the intent and returns. Per subscription, one sender at a time (a [Mutex])
 * sends the LATEST desired value once the request in flight is done, and sends nothing when desired already
 * equals what the server confirmed. So five taps cost at most two PATCHes (the first one that was already
 * in flight, then the final value), not five, and requests can never be reordered on the wire.
 *
 * A response only updates [PauseUiState.confirmed]: a success that lands after a newer tap never rewrites
 * the newer [PauseUiState.desired]; the loop then sends that newer value. Runs on the application scope so
 * leaving the screen mid-request neither cancels the request nor loses the result.
 */
@Singleton
class PauseCoordinator
    @Inject
    constructor(
        private val sender: PauseSender,
        private val cache: SubscriptionCache,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val _states = MutableStateFlow<Map<String, PauseUiState>>(emptyMap())
        val states: StateFlow<Map<String, PauseUiState>> = _states.asStateFlow()

        private val _events = Channel<PauseEvent>(Channel.BUFFERED)

        /** One-shot: each failure is delivered once, buffered until a collector (the screen) is there. */
        val events: Flow<PauseEvent> = _events.receiveAsFlow()

        private val locks = ConcurrentHashMap<String, Mutex>()

        fun setPaused(
            id: String,
            paused: Boolean,
        ) {
            _states.update { all ->
                val current = all[id]
                // While a request is in flight its base is the truth; otherwise trust the freshest server copy.
                val confirmed =
                    if (current?.syncing == true) current.confirmed else cache[id]?.isPaused ?: current?.confirmed ?: !paused
                all + (id to PauseUiState(desired = paused, confirmed = confirmed, syncing = current?.syncing == true || paused != confirmed))
            }
            scope.launch { drain(id) }
        }

        private suspend fun drain(id: String): Unit =
            locks.getOrPut(id) { Mutex() }.withLock {
                while (true) {
                    val state = _states.value[id] ?: return
                    if (state.desired == state.confirmed) {
                        update(id) { it.copy(syncing = false) }
                        return
                    }
                    val sending = state.desired
                    update(id) { it.copy(syncing = true) }
                    when (val result = sender.send(id, sending)) {
                        is Outcome.Success -> {
                            cache.put(result.value)
                            val serverValue = result.value.isPaused
                            update(id) {
                                // A server that did not apply what we sent must not make us loop forever.
                                val settle = serverValue != sending && it.desired == sending
                                it.copy(confirmed = serverValue, desired = if (settle) serverValue else it.desired)
                            }
                        }
                        is Outcome.Failure -> {
                            var finalChoiceRejected = false
                            update(id) {
                                // If the user already tapped back to the confirmed value there is nothing to complain about.
                                finalChoiceRejected = it.desired == sending
                                it.copy(desired = it.confirmed, syncing = false, lastError = result.error.takeIf { finalChoiceRejected })
                            }
                            if (finalChoiceRejected) _events.trySend(PauseEvent.Failed(id, result.error))
                            return
                        }
                    }
                }
            }

        private fun update(
            id: String,
            transform: (PauseUiState) -> PauseUiState,
        ) = _states.update { all -> all[id]?.let { all + (id to transform(it)) } ?: all }
    }
