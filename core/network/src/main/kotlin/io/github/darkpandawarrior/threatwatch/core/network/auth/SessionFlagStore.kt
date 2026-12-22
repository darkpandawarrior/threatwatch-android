package io.github.darkpandawarrior.threatwatch.core.network.auth

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Persists the one bit that must survive process death: has the user signed out. */
interface SessionFlagStore {
    /** True once the user signed out. False, the default, means signed in: a new install needs no sign-in step. */
    val signedOut: Flow<Boolean>

    suspend fun setSignedOut(value: Boolean)
}

/** DataStore-backed; the file is `session.preferences_pb` (see `NetworkModule`). */
class DataStoreSessionFlagStore(private val store: DataStore<Preferences>) : SessionFlagStore {
    override val signedOut: Flow<Boolean> = store.data.map { it[SIGNED_OUT] ?: false }

    override suspend fun setSignedOut(value: Boolean) {
        store.edit { it[SIGNED_OUT] = value }
    }

    companion object {
        private val SIGNED_OUT = booleanPreferencesKey("signed_out")

        /** Whether the user had signed out is lost with a damaged file, so it is taken to have been. */
        internal val whenDamaged = ReplaceFileCorruptionHandler { preferencesOf(SIGNED_OUT to true) }
    }
}
