package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant

/**
 * How the saved feed stands. [fetched], what the last request came to, is not enough without a network: a copy under
 * 15 minutes old is shown with no request at all, and an answer from before the network went says nothing about now.
 * So with [online] false, a saved copy is told as a saved copy from [savedAt].
 */
internal class SavedFeedStatus(
    fetched: StateFlow<FeedFreshness>,
    savedAt: Flow<Instant?>,
    online: Flow<Boolean>,
    scope: CoroutineScope,
) : FeedCacheStatus {
    override val freshness: StateFlow<FeedFreshness> =
        combine(fetched, savedAt, online) { last, at, connected ->
            if (!connected && at != null) FeedFreshness.Offline(at) else last
        }.stateIn(scope, SharingStarted.Eagerly, fetched.value)
}
