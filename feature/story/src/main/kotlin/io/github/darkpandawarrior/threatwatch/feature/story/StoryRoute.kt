package io.github.darkpandawarrior.threatwatch.feature.story

import kotlinx.serialization.Serializable

/**
 * One story, opened from any list (feed, subscription matches, a push window). [activityKey] is the story's
 * `activity_key`. With a [subscriptionId] the story is loaded as a match of that subscription; without, as a
 * plain feed story.
 *
 * [title] and [section] are optional hints from the card that was tapped: the screen shows them at once, so
 * the shared-element transition has a landing target while the full story loads.
 */
@Serializable
data class StoryRoute(
    val activityKey: String,
    val subscriptionId: String? = null,
    val title: String? = null,
    val section: String? = null,
) {
    /** The property names, which are also the SavedStateHandle keys. */
    object Args {
        const val ACTIVITY_KEY = "activityKey"
        const val SUBSCRIPTION_ID = "subscriptionId"
        const val TITLE = "title"
        const val SECTION = "section"
    }
}
