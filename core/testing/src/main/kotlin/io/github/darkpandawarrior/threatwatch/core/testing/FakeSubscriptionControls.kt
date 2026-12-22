package io.github.darkpandawarrior.threatwatch.core.testing

import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * A [SubscriptionControls] that records what the screen asked for. [emit] plays a failed pause from the
 * server; [deleteResult] scripts the commit. [deleteGate] (when set) holds `delete` open.
 */
class FakeSubscriptionControls : SubscriptionControls {
    private val states = MutableStateFlow<Map<String, PauseUiState>>(emptyMap())
    override val pauseStates: StateFlow<Map<String, PauseUiState>> = states

    private val events = Channel<PauseEvent>(Channel.BUFFERED)
    override val pauseEvents: Flow<PauseEvent> = events.receiveAsFlow()

    val pauseCalls = mutableListOf<Pair<String, Boolean>>()
    val deleteCalls = mutableListOf<String>()
    val detachedDeletes = mutableListOf<String>()
    var deleteResult: (String) -> Outcome<Unit> = { Outcome.Success(Unit) }

    fun setState(
        id: String,
        state: PauseUiState,
    ) {
        states.value = states.value + (id to state)
    }

    /** As the real coordinator does it: the state carries the error first, then the event goes out. */
    fun emit(event: PauseEvent) {
        if (event is PauseEvent.Failed) {
            val held = states.value[event.id] ?: PauseUiState(desired = false, confirmed = false, syncing = false)
            setState(event.id, held.copy(lastError = event.error ?: DataError.Network.Unknown, reported = false))
        }
        events.trySend(event)
    }

    override fun markFailureReported(id: String) {
        states.value[id]?.let { setState(id, it.copy(reported = true)) }
    }

    override fun setPaused(
        id: String,
        paused: Boolean,
    ) {
        pauseCalls += id to paused
        states.value = states.value + (id to PauseUiState(desired = paused, confirmed = !paused, syncing = true))
    }

    override fun sendPaused(
        id: String,
        paused: Boolean,
    ) = setPaused(id, paused)

    override suspend fun delete(id: String): Outcome<Unit> {
        deleteCalls += id
        return deleteResult(id)
    }

    override fun deleteDetached(id: String) {
        detachedDeletes += id
    }
}
