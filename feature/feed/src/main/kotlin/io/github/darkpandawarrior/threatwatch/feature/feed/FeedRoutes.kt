package io.github.darkpandawarrior.threatwatch.feature.feed

import kotlinx.serialization.Serializable

/** The feed (a top-level destination). Opening a story is the host's job: see `onOpenStory` on [FeedDestination]. */
@Serializable
data object FeedRoute

/**
 * The feed narrowed to a set of filters, pushed on top of whatever asked for it. [encodedFilters] is written by
 * `FeedFiltersCodec`. It is not named `filters` because navigation stores arguments in the `SavedStateHandle` under
 * their property names, and the feed already keeps its filters under that one.
 */
@Serializable
data class FilteredFeedRoute(val encodedFilters: String) {
    object Args {
        const val ENCODED_FILTERS = "encodedFilters"
    }
}
