package io.github.darkpandawarrior.threatwatch.core.domain

import kotlinx.coroutines.flow.Flow

/** The switch for letting the phone's assistant call the app: next alert, latest titles, pause and resume. */
interface AssistantAccess {
    /** False below Android 16, where the switch is not shown. */
    val supported: Boolean

    /** Off until the user turns it on. */
    val enabled: Flow<Boolean>

    suspend fun setEnabled(on: Boolean)
}
