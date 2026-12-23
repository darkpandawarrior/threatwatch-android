package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.subscription.OffsetPage
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.data.subscription.allSubscriptions as walkSubscriptions
import io.github.darkpandawarrior.threatwatch.core.data.subscription.toModel
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WindowSample
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import java.time.Instant
import javax.inject.Inject

/** The API caps `limit` at 50. */
private const val SAMPLE_LIMIT = 50

/** Four pages of stories, which is the most that two windows are compared on. */
private const val STORY_PAGES = 4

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
            pages: Int,
        ): Outcome<CardSample> {
            val query = FeedQuery(filters = FeedFilters(entities = filters))
            val cards = mutableListOf<StoryCard>()
            var read = 0
            while (true) {
                val result =
                    reporter.outcome("insight-cards", { api.feedCards(query, from, to, SAMPLE_LIMIT, offset = cards.size) }) { it }
                val page =
                    when (result) {
                        is Outcome.Failure -> return result
                        is Outcome.Success -> result.value
                    }
                cards += page.items.map { it.toModel() }
                if (++read >= pages || !page.hasNext || page.items.isEmpty()) return Outcome.Success(CardSample(cards, page.count))
            }
        }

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

        override suspend fun allSubscriptions(): Outcome<List<Subscription>> =
            walkSubscriptions { limit, offset ->
                reporter.outcome(
                    "insight-subscriptions",
                    {
                        val page = api.getSubscriptions(limit, offset)
                        OffsetPage(page.items.map { it.toModel() }, page.hasNext, page.count)
                    },
                ) { it }
            }
                // The pause switches are reconciled against this cache.
                .also { if (it is Outcome.Success) cache.putAll(it.value) }
    }
