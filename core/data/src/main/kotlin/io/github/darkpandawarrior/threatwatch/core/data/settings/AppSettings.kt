package io.github.darkpandawarrior.threatwatch.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** What the user has chosen. [themeMode] is the stored name (the UI layer owns the enum); null means never chosen. */
data class AppPrefs(
    val themeMode: String?,
    val onboardingSeen: Boolean,
)

/**
 * The user's own settings: theme and whether the intro was seen. Not sensitive, so a plain DataStore. The
 * first emission is the stored value, so a screen that waits for it never paints the wrong theme first.
 */
@Singleton
class AppSettings internal constructor(
    private val store: DataStore<Preferences>,
) {
    @Inject constructor(
        @ApplicationContext context: Context,
    ) : this(context.settingsDataStore)

    val prefs: Flow<AppPrefs> =
        store.data.map { AppPrefs(themeMode = it[THEME], onboardingSeen = it[ONBOARDING_SEEN] ?: false) }

    suspend fun setThemeMode(name: String) {
        store.edit { it[THEME] = name }
    }

    suspend fun setOnboardingSeen(seen: Boolean) {
        store.edit { it[ONBOARDING_SEEN] = seen }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
    }
}
