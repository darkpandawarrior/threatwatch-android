package io.github.darkpandawarrior.threatwatch.feature.feed

import kotlinx.serialization.Serializable

/** The feed (a top-level destination). */
@Serializable
data object FeedRoute

/**
 * One story, opened from a card. [key] is the story's `activity_key`. [title] and [section] are what the
 * card already knew: the detail shows them at once, so the shared-element transition has a landing
 * target while the full story loads.
 */
@Serializable
data class StoryDetailRoute(
    val key: String,
    val title: String? = null,
    val section: String? = null,
) {
    /** The property names, which are also the SavedStateHandle keys. */
    object Args {
        const val KEY = "key"
        const val TITLE = "title"
        const val SECTION = "section"
    }
}
