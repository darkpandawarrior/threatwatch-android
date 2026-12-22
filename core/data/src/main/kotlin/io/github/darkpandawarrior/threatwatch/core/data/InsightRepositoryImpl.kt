package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import java.time.Instant
import javax.inject.Inject

/** The API caps `limit` at 50. */
private const val SAMPLE_LIMIT = 50

class InsightRepositoryImpl
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val reporter: ErrorReporter,
    ) : InsightRepository {
        override suspend fun cardsIn(
            filters: SubscriptionFilters,
            from: Instant,
            to: Instant,
        ): Outcome<CardSample> =
            reporter.outcome(
                "insight-cards",
                { api.feedCards(FeedQuery(filters = FeedFilters(entities = filters)), from, to, SAMPLE_LIMIT, offset = 0) },
            ) { page -> CardSample(page.items.map { it.toModel() }, page.count) }
    }
