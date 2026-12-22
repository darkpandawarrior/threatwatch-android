package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.data.subscription.toModel
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WindowSample
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import java.time.Instant
import javax.inject.Inject

/** The API caps `limit` at 50. */
private const val SAMPLE_LIMIT = 50

/** Four pages of stories, which is the most that two windows are compared on. */
private const val STORY_PAGES = 4

/** Bounds the walk through the subscription list to 1000 entries. */
private const val SUBSCRIPTION_PAGES = 20

class InsightRepositoryImpl
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val reporter: ErrorReporter,
        private val cache: SubscriptionCache,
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

        override suspend fun storiesIn(
            from: Instant,
            to: Instant,
        ): Outcome<WindowSample> {
            val stories = mutableListOf<Story>()
            var pages = 0
            while (true) {
                val result =
                    reporter.outcome(
                        "insight-window",
                        {
                            api.getFeedExpanded(
                                limit = SAMPLE_LIMIT,
                                offset = stories.size,
                                publishedFrom = from.toString(),
                                publishedTo = to.toString(),
                            )
                        },
                    ) { it }
                val page =
                    when (result) {
                        is Outcome.Failure -> return result
                        is Outcome.Success -> result.value
                    }
                stories += page.items.map { it.toModel() }
                if (++pages == STORY_PAGES || !page.hasNext || page.items.isEmpty()) {
                    return Outcome.Success(WindowSample(stories, page.count))
                }
            }
        }

        override suspend fun allSubscriptions(): Outcome<List<Subscription>> {
            val all = mutableListOf<Subscription>()
            repeat(SUBSCRIPTION_PAGES) {
                // Mapped inside the call: a value the app cannot read is then a failure and not a crash.
                val result =
                    reporter.outcome(
                        "insight-subscriptions",
                        {
                            val page = api.getSubscriptions(SAMPLE_LIMIT, all.size)
                            page.hasNext to page.items.map { it.toModel() }
                        },
                    ) { it }
                val (hasNext, items) =
                    when (result) {
                        is Outcome.Failure -> return result
                        is Outcome.Success -> result.value
                    }
                all += items
                if (!hasNext) {
                    // The pause switches are reconciled against this cache.
                    cache.putAll(all)
                    return Outcome.Success(all)
                }
                // More is promised but nothing came: the list cannot be completed.
                if (items.isEmpty()) return Outcome.Failure(DataError.Network.Unknown)
            }
            return Outcome.Failure(DataError.Network.Unknown)
        }
    }
