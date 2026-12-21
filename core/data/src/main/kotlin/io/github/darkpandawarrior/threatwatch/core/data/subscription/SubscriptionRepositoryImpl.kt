package io.github.darkpandawarrior.threatwatch.core.data.subscription

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import io.github.darkpandawarrior.threatwatch.core.domain.DraftError
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Sends one pause or resume. The seam [PauseCoordinator] depends on, so it can be tested without HTTP. */
fun interface PauseSender {
    suspend fun send(
        id: String,
        paused: Boolean,
    ): Outcome<Subscription>
}

/** A push window holds at most 200 stories (server cap). */
internal const val WINDOW_STORY_CAP = 200
private const val LIST_PAGE_SIZE = 20

/** `get()` pages through the list when the cache misses; this bounds that walk to 1000 subscriptions. */
private const val MAX_LOOKUP_PAGES = 20

@Singleton
class SubscriptionRepositoryImpl
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val cache: SubscriptionCache,
        private val errors: SubscriptionErrorSink,
    ) : SubscriptionRepository, PauseSender {
        /** Live list sources, so a create or delete can invalidate them and the pager refetches. */
        private val liveSources: MutableSet<OffsetPagingSource<Subscription>> = ConcurrentHashMap.newKeySet()

        /**
         * The list, paged. Each item is overlaid with the cache as the page is read, so a patch or pause that
         * completed since the last load shows after the next one (writes invalidate the live sources). The overlay
         * must NOT be a `combine` with the cache: that re-emits the same PagingData on every cache write, and a
         * PagingData can only be collected once ("Attempt to collect twice from pageEventFlow").
         */
        override fun subscriptions(): Flow<PagingData<Subscription>> =
            Pager(PagingConfig(pageSize = LIST_PAGE_SIZE, initialLoadSize = LIST_PAGE_SIZE, enablePlaceholders = false)) {
                newListSource()
            }.flow.map { paging -> paging.map { cache[it.id] ?: it } }

        internal fun newListSource(): OffsetPagingSource<Subscription> =
            OffsetPagingSource { limit, offset -> listPage(limit, offset) }.also { source ->
                liveSources += source
                source.registerInvalidatedCallback { liveSources -= source }
            }

        private suspend fun listPage(
            limit: Int,
            offset: Int,
        ): Outcome<OffsetPage<Subscription>> =
            errors.call("subscriptions.list") {
                val page = api.getSubscriptions(limit, offset)
                val items = page.items.map { it.toModel() }
                cache.putAll(items)
                OffsetPage(items, page.hasNext)
            }

        private fun invalidateLists() = liveSources.toList().forEach { it.invalidate() }

        override suspend fun get(id: String): Outcome<Subscription> {
            cache[id]?.let { return Outcome.Success(it) }
            // No GET-one endpoint: walk the list (which fills the cache) until it turns up.
            var offset = 0
            repeat(MAX_LOOKUP_PAGES) {
                when (val page = listPage(MAX_PAGE_LIMIT, offset)) {
                    is Outcome.Failure -> return page
                    is Outcome.Success -> {
                        page.value.items.firstOrNull { it.id == id }?.let { return Outcome.Success(it) }
                        if (!page.value.hasNext || page.value.items.isEmpty()) return Outcome.Failure(DataError.NotFound)
                        offset += page.value.items.size
                    }
                }
            }
            return Outcome.Failure(DataError.NotFound)
        }

        override suspend fun create(draft: SubscriptionDraft): Outcome<Subscription> {
            draft.validate().firstOrNull()?.let { return Outcome.Failure(it.toValidation()) }
            val body = draft.toCreateRequest() ?: return Outcome.Failure(DataError.Validation("cadence", "Incomplete cadence"))
            return errors.call("subscriptions.create") { api.createSubscription(body).toModel() }
                .also { if (it is Outcome.Success) onWritten(it.value, listChanged = true) }
        }

        override suspend fun update(
            id: String,
            patch: SubscriptionPatch,
        ): Outcome<Subscription> {
            val body = patch.toJson()
            // Nothing to send (an editor save with no changes, or only the ignored pause flag).
            if (body.isEmpty()) return get(id)
            return patchWith(id, body)
        }

        override suspend fun send(
            id: String,
            paused: Boolean,
        ): Outcome<Subscription> = patchWith(id, pauseBody(paused))

        private suspend fun patchWith(
            id: String,
            body: JsonObject,
        ): Outcome<Subscription> =
            errors.call("subscriptions.patch") { api.patchSubscription(id, body).toModel() }
                .also { if (it is Outcome.Success) onWritten(it.value, listChanged = false) }

        private fun onWritten(
            subscription: Subscription,
            listChanged: Boolean,
        ) {
            cache.put(subscription)
            if (listChanged) invalidateLists()
        }

        override suspend fun delete(id: String): Outcome<Unit> {
            val result =
                errors.call("subscriptions.delete") {
                    val response = api.deleteSubscription(id)
                    if (!response.isSuccessful) throw HttpException(response)
                }
            // Already gone is what the caller wanted.
            if (result is Outcome.Failure && result.error != DataError.NotFound) return result
            cache.remove(id)
            invalidateLists()
            return Outcome.Success(Unit)
        }

        override fun matches(id: String): Flow<PagingData<StoryCard>> =
            Pager(PagingConfig(pageSize = LIST_PAGE_SIZE, initialLoadSize = LIST_PAGE_SIZE, enablePlaceholders = false)) {
                newMatchesSource(id)
            }.flow

        internal fun newMatchesSource(id: String): OffsetPagingSource<StoryCard> =
            OffsetPagingSource { limit, offset ->
                errors.call("subscriptions.matches") {
                    val page = api.getMatches(id, limit, offset)
                    OffsetPage(page.items.map { it.toMatchCard() }, page.hasNext)
                }
            }

        override suspend fun match(
            id: String,
            key: String,
        ): Outcome<Story> = errors.call("subscriptions.match") { api.getMatchedStory(id, key).toMatchStory() }

        override suspend fun windowMatches(
            subscriptionId: String,
            windowId: String,
        ): Outcome<WindowMatches> =
            errors.call("subscriptions.window") {
                val stories = mutableListOf<StoryCard>()
                var window = api.getWindowMatches(subscriptionId, windowId, MAX_PAGE_LIMIT, 0)
                val head = window.window.toModel()
                while (true) {
                    stories += window.items.map { it.toMatchCard() }
                    if (!window.hasNext || window.items.isEmpty() || stories.size >= WINDOW_STORY_CAP) break
                    window = api.getWindowMatches(subscriptionId, windowId, MAX_PAGE_LIMIT, stories.size)
                }
                WindowMatches(head, stories.take(WINDOW_STORY_CAP))
            }
    }

private fun DraftError.toValidation(): DataError.Validation =
    when (this) {
        DraftError.NameBlank -> DataError.Validation("name", "Name must not be blank")
        DraftError.NoFilter -> DataError.Validation("filters", "At least one filter must remain")
        is DraftError.MissingCadenceField -> DataError.Validation("cadence", "Missing cadence field: ${field.name}")
        is DraftError.CadenceFieldOutOfRange -> DataError.Validation("cadence", "Cadence field out of range: ${field.name}")
    }
