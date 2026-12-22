package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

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
    /** The server's value is not known: while [syncing] a request is still owed, afterwards it could not be read back. */
    val unverified: Boolean = false,
    /** A screen has told the user about [lastError], so no other screen has to. */
    val reported: Boolean = false,
)

sealed interface PauseEvent {
    /** The user's final choice for [id] was rejected and the switch has snapped back: shake it, show a snackbar. */
    data class Failed(
        val id: String,
        val error: DataError? = null,
    ) : PauseEvent
}


/**
 * The subscription actions that outlive a screen: pause and delete. Features use this instead of the
 * repository or `PauseCoordinator`. Pause and [deleteDetached] run on the application scope and [delete] is
 * non-cancellable, so a ViewModel that is cleared inside an undo window does not lose the request.
 */
interface SubscriptionControls {
    /** Per subscription id, what its pause switch should show. Missing id: nothing pending, trust the list. */
    val pauseStates: StateFlow<Map<String, PauseUiState>>

    /** One-shot failures. Single consumer: exactly one screen ViewModel may collect it. */
    val pauseEvents: Flow<PauseEvent>

    /** The screen in front of the user has shown the last failure of [id]. */
    fun markFailureReported(id: String)

    /** Records the intent and returns; the request is sent in the background. */
    fun setPaused(
        id: String,
        paused: Boolean,
    )

    /** [setPaused], but the request goes out even if the copy held here already says [paused]: it can be old. */
    fun sendPaused(
        id: String,
        paused: Boolean,
    )

    /** Deletes and finishes even if the caller is cancelled half way (a delete must not be torn in two). */
    suspend fun delete(id: String): Outcome<Unit>

    /** Fire and forget: for when the screen that owned the undo window is already gone. */
    fun deleteDetached(id: String)
}
