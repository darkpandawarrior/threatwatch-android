package io.github.darkpandawarrior.threatwatch.widget

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.database.BackendId
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The widget's own copy of what it may show, written by [WidgetRefreshWorker] from stories already filtered by their
 * marking. The widget never reads the saved feed: that holds cards, which carry no marking.
 */
@Singleton
class WidgetStories
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val backend: BackendId,
    ) {
        private val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

        @Serializable
        private data class Saved(
            val key: String,
            val title: String,
            val section: String,
            val publishedAt: Long,
        )

        fun save(stories: List<StoryCard>) {
            val saved = stories.map { Saved(it.activityKey, it.title, it.sectionLabel, it.publishedAt.toEpochMilli()) }
            prefs.edit().putString(KEY, Json.encodeToString(saved)).putString(BACKEND, backend.value).apply()
        }

        fun clear() = prefs.edit().remove(KEY).apply()

        /**
         * Null until the first [save]. A copy from another backend, or an unreadable one, counts as none; the next
         * refresh writes over it.
         */
        fun read(): List<StoryCard>? {
            if (prefs.getString(BACKEND, null) != backend.value) return null
            val json = prefs.getString(KEY, null) ?: return null
            return runCatching { Json.decodeFromString<List<Saved>>(json) }.getOrNull()?.map {
                StoryCard(it.key, it.title, atAGlance = "", Instant.ofEpochMilli(it.publishedAt), it.section, readTimeMinutes = 0)
            }
        }

        /** [read] now and again after every [save]. */
        val stories: Flow<List<StoryCard>?> =
            callbackFlow {
                // Held here for as long as the flow is collected: the preferences keep only a weak reference.
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                trySend(read())
                awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }.conflate()

        private companion object {
            const val KEY = "stories"
            const val BACKEND = "backend"
        }
    }
