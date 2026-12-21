package io.github.darkpandawarrior.threatwatch.core.data.device

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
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

/**
 * Tokens and the device id are sealed with [secretBox] (Keystore AES-GCM in the app) before they reach
 * DataStore, each bound to its own key name. A value that cannot be opened (written before sealing was
 * introduced, restored onto another device, tampered) reads as absent, which for a push token is the
 * safe outcome: FCM issues a fresh one and registration runs again.
 */
class DataStorePushTokenStore(
    private val store: DataStore<Preferences>,
    private val secretBox: SecretBox = SecretBox.Plain,
) : PushTokenStore {
    override val state: Flow<PushTokenState> =
        store.data.map {
            PushTokenState(
                latestToken = it[LATEST]?.let { v -> secretBox.open(v, LATEST.name) },
                registeredToken = it[REGISTERED]?.let { v -> secretBox.open(v, REGISTERED.name) },
                deviceId = it[DEVICE_ID]?.let { v -> secretBox.open(v, DEVICE_ID.name) },
            )
        }

    override suspend fun setLatestToken(token: String) {
        store.edit { it[LATEST] = secretBox.seal(token, LATEST.name) }
    }

    override suspend fun markRegistered(
        token: String,
        deviceId: String,
    ) {
        store.edit {
            it[REGISTERED] = secretBox.seal(token, REGISTERED.name)
            it[DEVICE_ID] = secretBox.seal(deviceId, DEVICE_ID.name)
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
