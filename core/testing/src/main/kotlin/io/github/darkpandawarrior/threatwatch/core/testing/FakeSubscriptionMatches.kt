package io.github.darkpandawarrior.threatwatch.core.testing

import androidx.paging.PagingData
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import kotlinx.coroutines.flow.Flow

/**
 * A [SubscriptionRepository] that only answers `match`, which is all a story screen opened from a
 * subscription needs. [calls] records `(subscriptionId, activityKey)`. Everything else fails loudly.
 */
class FakeSubscriptionMatches : SubscriptionRepository {
    val calls = mutableListOf<Pair<String, String>>()
    var result: Outcome<Story> = Outcome.Failure(DataError.NotFound)

    override suspend fun match(
        id: String,
        key: String,
    ): Outcome<Story> {
        calls += id to key
        return result
    }

    override fun subscriptions(): Flow<PagingData<Subscription>> = unused()

    override suspend fun get(id: String): Outcome<Subscription> = unused()

    override fun observe(id: String): Flow<Subscription?> = unused()

    override suspend fun create(draft: SubscriptionDraft): Outcome<Subscription> = unused()

    override suspend fun update(
        id: String,
        patch: SubscriptionPatch,
    ): Outcome<Subscription> = unused()

    override suspend fun delete(id: String): Outcome<Unit> = unused()

    override fun matches(
        id: String,
        onTotal: ((Int) -> Unit)?,
    ): Flow<PagingData<StoryCard>> = unused()

    override suspend fun windowMatches(
        subscriptionId: String,
        windowId: String,
    ): Outcome<WindowMatches> = unused()

    private fun unused(): Nothing = error("not used by a story screen")
}
