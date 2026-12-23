package io.github.darkpandawarrior.threatwatch.core.testing

import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WindowSample
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import java.time.Instant

/** One [InsightRepository.cardsIn] call. */
data class CardsCall(
    val filters: SubscriptionFilters,
    val from: Instant,
    val to: Instant,
)

/** One [InsightRepository.storiesIn] call. */
data class WindowCall(
    val from: Instant,
    val to: Instant,
)

/** A scriptable [InsightRepository]. [result] may suspend, which is how a test makes one answer slow. */
class FakeInsightRepository : InsightRepository {
    val calls = mutableListOf<CardsCall>()
    var result: suspend (CardsCall) -> Outcome<CardSample> = { Outcome.Success(CardSample(emptyList(), 0)) }

    override suspend fun cardsIn(
        filters: SubscriptionFilters,
        from: Instant,
        to: Instant,
        pages: Int,
    ): Outcome<CardSample> {
        val call = CardsCall(filters, from, to)
        calls += call
        return result(call)
    }

    val windowCalls = mutableListOf<WindowCall>()
    var window: suspend (WindowCall) -> Outcome<WindowSample> = { Outcome.Success(WindowSample(emptyList(), 0)) }

    override suspend fun storiesIn(
        from: Instant,
        to: Instant,
    ): Outcome<WindowSample> {
        val call = WindowCall(from, to)
        windowCalls += call
        return window(call)
    }

    var subscriptionCalls = 0
    var subscriptions: suspend () -> Outcome<List<Subscription>> = { Outcome.Success(emptyList()) }

    override suspend fun allSubscriptions(): Outcome<List<Subscription>> {
        subscriptionCalls++
        return subscriptions()
    }
}
