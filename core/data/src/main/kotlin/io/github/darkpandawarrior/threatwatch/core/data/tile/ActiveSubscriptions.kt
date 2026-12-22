package io.github.darkpandawarrior.threatwatch.core.data.tile

import io.github.darkpandawarrior.threatwatch.core.data.subscription.OffsetPage
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.allSubscriptions
import io.github.darkpandawarrior.threatwatch.core.data.subscription.call
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import javax.inject.Inject

/** How many subscriptions are not paused. */
class ActiveSubscriptions
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val errors: SubscriptionErrorSink,
    ) {
        suspend fun count(): Outcome<Int> =
            when (val all = allSubscriptions(page = ::page)) {
                is Outcome.Failure -> all
                is Outcome.Success -> Outcome.Success(all.value.count { !it.isPaused })
            }

        // The rows as sent: a count needs only the pause flag, so a row the app cannot otherwise read still counts.
        private suspend fun page(
            limit: Int,
            offset: Int,
        ): Outcome<OffsetPage<SubscriptionDto>> =
            errors.call("subscriptions.count") {
                val page = api.getSubscriptions(limit, offset)
                OffsetPage(page.items, page.hasNext, page.count)
            }
    }
