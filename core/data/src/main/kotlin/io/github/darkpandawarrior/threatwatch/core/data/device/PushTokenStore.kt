package io.github.darkpandawarrior.threatwatch.core.data.device

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * What this phone knows about its push registration. [isPending] is derived, not stored, so it cannot
 * disagree with the two tokens: a token the server has not been given yet is exactly "latest differs
 * from registered".
 */
data class PushTokenState(
    val latestToken: String? = null,
    val registeredToken: String? = null,
    val deviceId: String? = null,
) {
    val isPending: Boolean get() = latestToken != null && latestToken != registeredToken
}

/** Survives process death: FCM hands over a token once and may not repeat it. */
interface PushTokenStore {
    val state: Flow<PushTokenState>

    suspend fun snapshot(): PushTokenState = state.first()

    suspend fun setLatestToken(token: String)

    /** The server accepted [token] and named the device [deviceId]. */
    suspend fun markRegistered(
        token: String,
        deviceId: String,
    )

    /** Forget the server-side registration but keep the latest token, so the next sign-in registers again. */
    suspend fun clearRegistration()
}

class DataStorePushTokenStore(
    private val store: DataStore<Preferences>,
) : PushTokenStore {
    override val state: Flow<PushTokenState> =
        store.data.map {
            PushTokenState(
                latestToken = it[LATEST],
                registeredToken = it[REGISTERED],
                deviceId = it[DEVICE_ID],
            )
        }

    override suspend fun setLatestToken(token: String) {
        store.edit { it[LATEST] = token }
    }

    override suspend fun markRegistered(
        token: String,
        deviceId: String,
    ) {
        store.edit {
            it[REGISTERED] = token
            it[DEVICE_ID] = deviceId
        }
    }

    override suspend fun clearRegistration() {
        store.edit {
            it.remove(REGISTERED)
            it.remove(DEVICE_ID)
        }
    }

    private companion object {
        val LATEST = stringPreferencesKey("latest_token")
        val REGISTERED = stringPreferencesKey("registered_token")
        val DEVICE_ID = stringPreferencesKey("device_id")
    }
}
