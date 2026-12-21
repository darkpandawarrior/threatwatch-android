package io.github.darkpandawarrior.threatwatch.core.testing

import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A [FeedCacheStatus] a test drives by hand: set [state] to simulate the cache going offline and back. */
class FakeFeedCacheStatus : FeedCacheStatus {
    val state = MutableStateFlow<FeedFreshness>(FeedFreshness.Live)
    override val freshness: StateFlow<FeedFreshness> = state
}
