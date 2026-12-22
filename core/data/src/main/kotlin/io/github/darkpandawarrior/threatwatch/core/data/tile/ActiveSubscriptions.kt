package io.github.darkpandawarrior.threatwatch.core.data.tile

import io.github.darkpandawarrior.threatwatch.core.data.subscription.MAX_PAGE_LIMIT
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.call
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import javax.inject.Inject

/** Bounds the walk to 1000 subscriptions, as the repository's lookup does. */
private const val MAX_PAGES = 20

/** How many subscriptions are not paused. The API has no such count, so this walks the list. */
class ActiveSubscriptions
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val errors: SubscriptionErrorSink,
    ) {
        suspend fun count(): Outcome<Int> =
            errors.call("subscriptions.count") {
                var offset = 0
                var active = 0
                for (page in 1..MAX_PAGES) {
                    val result = api.getSubscriptions(MAX_PAGE_LIMIT, offset)
                    active += result.items.count { !it.isPaused }
                    offset += result.items.size
                    if (!result.hasNext || result.items.isEmpty()) break
                }
                active
            }
    }
