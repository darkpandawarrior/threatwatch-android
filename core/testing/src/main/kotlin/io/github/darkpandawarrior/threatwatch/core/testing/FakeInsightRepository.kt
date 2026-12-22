package io.github.darkpandawarrior.threatwatch.core.testing

import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import java.time.Instant

/** One [InsightRepository.cardsIn] call. */
data class CardsCall(
    val filters: SubscriptionFilters,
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
    ): Outcome<CardSample> {
        val call = CardsCall(filters, from, to)
        calls += call
        return result(call)
    }
}
