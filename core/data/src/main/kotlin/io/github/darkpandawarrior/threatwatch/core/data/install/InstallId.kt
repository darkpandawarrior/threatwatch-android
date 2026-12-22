package io.github.darkpandawarrior.threatwatch.core.data.install

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.data.emptyIfDamaged
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.installDataStore: DataStore<Preferences> by preferencesDataStore(name = "install", corruptionHandler = emptyIfDamaged)

/** The anonymous install id. An interface so a screen's tests do not need DataStore. */
fun interface InstallIdSource {
    suspend fun get(): String
}

/**
 * A random id minted on first run and kept until the app is uninstalled. It is the only user id set on the
 * crash reporter: it ties one install's crashes together without being the FCM token, the device id or
 * anything from an account. The server never receives it.
 */
@Singleton
class InstallId internal constructor(private val store: DataStore<Preferences>) : InstallIdSource {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.installDataStore)

    override suspend fun get(): String {
        store.data.first()[KEY]?.let { return it }
        var minted = ""
        store.edit { prefs ->
            // Re-read inside the edit: two first callers must end up with the same id.
            minted = prefs[KEY] ?: UUID.randomUUID().toString().also { prefs[KEY] = it }
        }
        return minted
    }

    private companion object {
        val KEY = stringPreferencesKey("install_id")
    }
}
