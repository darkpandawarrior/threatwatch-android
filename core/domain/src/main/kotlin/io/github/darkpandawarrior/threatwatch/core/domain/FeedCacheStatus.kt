package io.github.darkpandawarrior.threatwatch.core.domain

import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** Whether the unfiltered feed on screen is current, or old rows served because the network was unreachable. */
sealed interface FeedFreshness {
    data object Live : FeedFreshness

    /** There is no network, or the last refresh failed for want of one; what is shown was fetched at [cachedAt]. */
    data class Offline(val cachedAt: Instant) : FeedFreshness
}

/**
 * Read side of the offline feed cache, kept apart from [NewsRepository] so the feed screen can show an
 * "Offline: showing stories from 14:05" banner. Only the unfiltered feed is cached, so this says nothing
 * about a filtered or searched query.
 */
interface FeedCacheStatus {
    val freshness: StateFlow<FeedFreshness>
}
