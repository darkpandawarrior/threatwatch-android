package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
import kotlin.time.Duration.Companion.seconds

/**
 * Optimistic pause and resume that survives rapid tapping.
 *
 * [setPaused] only records the intent and returns. Per subscription, one sender at a time (a [Mutex])
 * sends the LATEST desired value once the request in flight is done, and sends nothing when desired already
 * equals what the server confirmed (unless the caller asked for the request to be sent anyway). So five quick taps cost at most two PATCHes (the one already in
 * flight, then the final value), and requests for one subscription are never reordered.
 *
 * A response only updates [PauseUiState.confirmed]: a success that lands after a newer tap never rewrites
 * the newer [PauseUiState.desired]; the loop then sends that newer value. Runs on the application scope so
 * leaving the screen mid-request neither cancels the request nor loses the result.
 *
 * A failure that does not say whether the write landed (timeout, dropped connection, 5xx) is settled by
 * reading the subscription back. If that fails too and the user has tapped again, the last tap is sent.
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

        init {
            // A switch with nothing in flight follows the server's copy. Without this, one that settled while the
            // server could not be read would outrank every later list refresh.
            scope.launch {
                cache.state.collect { copies ->
                    _states.update { all ->
                        all.mapValues { (id, ui) ->
                            val server = copies[id]?.isPaused
                            if (ui.syncing || server == null || server == ui.confirmed) ui else PauseUiState(desired = server, confirmed = server, syncing = false)
                        }
                    }
                }
            }
        }

        fun markFailureReported(id: String) = update(id) { it.copy(reported = true) }

        /** [resend] sends even if the copy here already says [paused], which may be out of date. */
        fun setPaused(
            id: String,
            paused: Boolean,
            resend: Boolean = false,
        ) {
            _states.update { all ->
                val current = all[id]
                val inFlight = current?.syncing == true
                // While a request is in flight its base is the truth; otherwise trust the freshest server copy.
                val confirmed =
                    if (inFlight) current.confirmed else cache[id]?.isPaused ?: current?.confirmed ?: !paused
                val owed = resend || (inFlight && current.unverified)
                val syncing = inFlight || owed || paused != confirmed
                all + (id to PauseUiState(desired = paused, confirmed = confirmed, syncing = syncing, unverified = owed))
            }
            scope.launch { drain(id) }
        }

        private suspend fun drain(id: String): Unit =
            locks.getOrPut(id) { Mutex() }.withLock {
                while (true) {
                    val state = _states.value[id] ?: return
                    // While syncing, unverified means a request is owed: "desired == confirmed" proves nothing then.
                    if (state.desired == state.confirmed && !(state.syncing && state.unverified)) {
                        update(id) { it.copy(syncing = false) }
                        return
                    }
                    val sending = state.desired
                    update(id) { it.copy(syncing = true, unverified = false) }
                    val result = sender.send(id, sending)
                    val lost = result is Outcome.Failure && result.error.hidesTheOutcome()
                    val server = if (lost) sender.read(id).getOrNull() else result.getOrNull()
                    if (lost && server == null && _states.value[id]?.desired != sending) {
                        // The user has tapped back since. Sending that is right whatever happened to the first write.
                        update(id) { it.copy(unverified = true) }
                        continue
                    }
                    server?.let(cache::put)
                    if (result is Outcome.Failure && server?.isPaused != sending) {
                        var finalChoiceRejected = false
                        update(id) {
                            // If the user already tapped back to the confirmed value there is nothing to complain about.
                            finalChoiceRejected = it.desired == sending
                            val confirmed = server?.isPaused ?: it.confirmed
                            it.copy(
                                desired = confirmed,
                                confirmed = confirmed,
                                syncing = false,
                                lastError = result.error.takeIf { finalChoiceRejected },
                                reported = false,
                                unverified = lost && server == null,
                            )
                        }
                        if (finalChoiceRejected) _events.trySend(PauseEvent.Failed(id, result.error))
                        if (lost && server == null) scope.launch { askAgain(id) }
                        return
                    }
                    // Applied: the response said so, or the read back after a lost one did.
                    val serverValue = server?.isPaused ?: sending
                    update(id) {
                        // A server that did not apply what we sent must not make us loop forever.
                        val settle = serverValue != sending && it.desired == sending
                        it.copy(confirmed = serverValue, desired = if (settle) serverValue else it.desired)
                    }
                }
            }

        /**
         * The write may have landed: neither its answer nor the read back arrived. Left alone, the switch would show the
         * old value until the reader refreshed, so the server is asked again, waiting longer each time. A tap in between
         * sends and settles it, and this then has nothing to do.
         */
        private suspend fun askAgain(id: String) {
            for (wait in ASK_AGAIN_AFTER) {
                delay(wait)
                locks.getOrPut(id) { Mutex() }.withLock {
                    if (_states.value[id]?.unverified != true) return
                    val server = sender.read(id).getOrNull() ?: return@withLock
                    cache.put(server)
                    // A tap made while this was reading is newer than what was read.
                    update(id) {
                        if (it.syncing) it else it.copy(desired = server.isPaused, confirmed = server.isPaused, unverified = false)
                    }
                    return
                }
            }
        }

        private fun update(
            id: String,
            transform: (PauseUiState) -> PauseUiState,
        ) = _states.update { all -> all[id]?.let { all + (id to transform(it)) } ?: all }

        private companion object {
            /** Fifteen seconds in all. An outage that lasts longer is left to the next refresh. */
            val ASK_AGAIN_AFTER = listOf(1.seconds, 2.seconds, 4.seconds, 8.seconds)
        }
    }

/** True when the request may have reached the server and been applied. */
internal fun DataError.hidesTheOutcome(): Boolean = this is DataError.Network && this != DataError.Network.Unauthorized
