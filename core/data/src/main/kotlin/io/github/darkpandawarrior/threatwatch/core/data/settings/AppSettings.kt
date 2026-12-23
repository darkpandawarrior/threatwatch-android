package io.github.darkpandawarrior.threatwatch.core.data.settings

import io.github.darkpandawarrior.threatwatch.core.domain.ask.VisitLog
import java.time.Instant
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.longPreferencesKey
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import java.io.File
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val APP_LOCK = booleanPreferencesKey("app_lock")

// Whether the lock was on is lost with a damaged file, so it is taken to have been. A phone with no screen
// lock is still let in.
private val lockedIfDamaged = ReplaceFileCorruptionHandler { preferencesOf(APP_LOCK to true) }

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings", corruptionHandler = lockedIfDamaged)

/**
 * What the user has chosen. [themeMode] and [startScreen] are stored names (the UI layer owns the enums); null means
 * never chosen.
 */
data class AppPrefs(
    val themeMode: String?,
    val onboardingSeen: Boolean,
    val wallpaperColors: Boolean = false,
    val compactCards: Boolean = false,
    val reduceMotion: Boolean = false,
    val startScreen: String? = null,
    val appLock: Boolean = false,
    val lockAfterSeconds: Int = DEFAULT_LOCK_AFTER_SECONDS,
    /** Whether the phone's assistant may call the app's functions. Off until the user turns it on. */
    val assistantAccess: Boolean = false,
) {
    companion object {
        const val DEFAULT_LOCK_AFTER_SECONDS = 60
    }
}

/**
 * The user's own settings, from the theme to the app lock. Not sensitive, so a plain DataStore. The
 * first emission is the stored value, so a screen that waits for it never paints the wrong theme first.
 */
@Singleton
class AppSettings internal constructor(
    private val store: DataStore<Preferences>,
) : VisitLog {
    @Inject constructor(
        @ApplicationContext context: Context,
    ) : this(context.settingsDataStore)

    /** Settings kept in [file] instead of the user's, for the attack lab to switch without touching theirs. */
    constructor(
        file: File,
        scope: CoroutineScope,
    ) : this(PreferenceDataStoreFactory.create(scope = scope) { file })

    val prefs: Flow<AppPrefs> =
        store.data.map {
            AppPrefs(
                themeMode = it[THEME],
                onboardingSeen = it[ONBOARDING_SEEN] ?: false,
                wallpaperColors = it[WALLPAPER_COLORS] ?: false,
                compactCards = it[COMPACT_CARDS] ?: false,
                reduceMotion = it[REDUCE_MOTION] ?: false,
                startScreen = it[START_SCREEN],
                appLock = it[APP_LOCK] ?: false,
                lockAfterSeconds = it[LOCK_AFTER_SECONDS] ?: AppPrefs.DEFAULT_LOCK_AFTER_SECONDS,
                assistantAccess = it[ASSISTANT_ACCESS] ?: false,
            )
        }

    suspend fun setThemeMode(name: String) {
        store.edit { it[THEME] = name }
    }

    suspend fun setOnboardingSeen(seen: Boolean) {
        store.edit { it[ONBOARDING_SEEN] = seen }
    }

    suspend fun setWallpaperColors(on: Boolean) {
        store.edit { it[WALLPAPER_COLORS] = on }
    }

    suspend fun setCompactCards(on: Boolean) {
        store.edit { it[COMPACT_CARDS] = on }
    }

    suspend fun setReduceMotion(on: Boolean) {
        store.edit { it[REDUCE_MOTION] = on }
    }

    suspend fun setStartScreen(name: String) {
        store.edit { it[START_SCREEN] = name }
    }

    suspend fun setAppLock(on: Boolean) {
        store.edit { it[APP_LOCK] = on }
    }

    suspend fun setLockAfterSeconds(seconds: Int) {
        store.edit { it[LOCK_AFTER_SECONDS] = seconds }
    }

    suspend fun setAssistantAccess(on: Boolean) {
        store.edit { it[ASSISTANT_ACCESS] = on }
    }

    override suspend fun lastVisit(): Instant? = store.data.first()[LAST_VISIT]?.let(Instant::ofEpochMilli)

    override suspend fun visited(at: Instant) {
        store.edit { it[LAST_VISIT] = at.toEpochMilli() }
    }

    override suspend fun forget() {
        store.edit { it.remove(LAST_VISIT) }
    }

    private companion object {
        val LAST_VISIT = longPreferencesKey("last_visit")
        val THEME = stringPreferencesKey("theme_mode")
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val WALLPAPER_COLORS = booleanPreferencesKey("wallpaper_colors")
        val COMPACT_CARDS = booleanPreferencesKey("compact_cards")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val START_SCREEN = stringPreferencesKey("start_screen")
        val LOCK_AFTER_SECONDS = intPreferencesKey("lock_after_seconds")
        val ASSISTANT_ACCESS = booleanPreferencesKey("assistant_access")
    }
}
