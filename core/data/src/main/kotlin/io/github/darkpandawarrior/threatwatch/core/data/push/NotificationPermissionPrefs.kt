package io.github.darkpandawarrior.threatwatch.core.data.push

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.data.emptyIfDamaged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.notificationPrefsStore: DataStore<Preferences> by preferencesDataStore(name = "notification_prefs", corruptionHandler = emptyIfDamaged)

/**
 * Whether the app has ever shown the system notification-permission dialog. Android reports "denied" and
 * "never asked" identically, so telling a permanent denial from a first launch needs this one bit
 * (see `notificationPermissionState`). Not sensitive, so not sealed.
 */
@Singleton
class NotificationPermissionPrefs
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val store = context.notificationPrefsStore
        val wasRequested: Flow<Boolean> = store.data.map { it[REQUESTED] ?: false }

        suspend fun markRequested() {
            store.edit { it[REQUESTED] = true }
        }

        private companion object {
            val REQUESTED = booleanPreferencesKey("permission_requested")
        }
    }
