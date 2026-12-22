package io.github.darkpandawarrior.threatwatch.core.data.subscription

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.NoOpErrorReporter
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.domain.toValidation
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCallEmpty
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Sends one pause or resume. [PauseCoordinator] depends on this, so it can be tested without HTTP. */
interface PauseSender {
    suspend fun send(
        id: String,
        paused: Boolean,
    ): Outcome<Subscription>

    /** The server's copy as it is now, never the cached one. For a [send] whose response was lost. */
    suspend fun read(id: String): Outcome<Subscription>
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
        private val reporter: ErrorReporter = NoOpErrorReporter,
    ) : SubscriptionRepository, PauseSender {
        /** Live list sources, so a create or delete can invalidate them and the pager refetches. */
        private val liveSources: MutableSet<OffsetPagingSource<Subscription>> = ConcurrentHashMap.newKeySet()

        /**
         * The list, paged. Each item is overlaid with the cache as the page is read. A write that changes what a row
         * shows invalidates the live sources, so the list refetches without a pull to refresh. The overlay
         * must NOT be a `combine` with the cache: that re-emits the same PagingData on every cache write, and a
         * PagingData can only be collected once ("Attempt to collect twice from pageEventFlow").
         */
        override fun subscriptions(): Flow<PagingData<Subscription>> =
            Pager(PagingConfig(pageSize = LIST_PAGE_SIZE, initialLoadSize = LIST_PAGE_SIZE, enablePlaceholders = false)) {
                newListSource()
            }.flow.map { paging -> paging.map { cache[it.id] ?: it } }

        internal fun newListSource(): OffsetPagingSource<Subscription> =
            OffsetPagingSource(key = { it.id }) { limit, offset -> listPage(limit, offset) }.also { source ->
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
                OffsetPage(items, page.hasNext, page.count)
            }

        private fun invalidateLists() = liveSources.toList().forEach { it.invalidate() }

        override suspend fun get(id: String): Outcome<Subscription> = cache[id]?.let { Outcome.Success(it) } ?: fetch(id)

        override fun observe(id: String): Flow<Subscription?> = cache.observe(id)

        override suspend fun read(id: String): Outcome<Subscription> {
            val held = cache[id]
            return fetch(id).also { if (it is Outcome.Success && rowChanged(held, it.value)) invalidateLists() }
        }

        /** No GET-one endpoint: walk the list (which fills the cache) until it turns up. */
        private suspend fun fetch(id: String): Outcome<Subscription> {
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
                .also { if (it is Outcome.Success) onWritten(it.value, listChanged = rowChanged(cache[id], it.value)) }

        /**
         * Whether a row must be refetched to show [now]: its name, filters, cadence or next fire time differ. A pause
         * that changed nothing else is drawn from the pause state, and refetching would move the list under the thumb.
         */
        private fun rowChanged(
            held: Subscription?,
            now: Subscription,
        ): Boolean = held?.copy(isPaused = now.isPaused, updatedAt = now.updatedAt) != now

        private fun onWritten(
            subscription: Subscription,
            listChanged: Boolean,
        ) {
            cache.put(subscription)
            if (listChanged) invalidateLists()
        }

        override suspend fun delete(id: String): Outcome<Unit> {
            val result = errors.outcomeOf("subscriptions.delete", apiCallEmpty { api.deleteSubscription(id) })
            // Already gone is what the caller wanted.
            if (result is Outcome.Failure && result.error != DataError.NotFound) return result
            cache.remove(id)
            invalidateLists()
            return Outcome.Success(Unit)
        }

        override fun matches(
            id: String,
            onTotal: ((Int) -> Unit)?,
        ): Flow<PagingData<StoryCard>> =
            Pager(PagingConfig(pageSize = LIST_PAGE_SIZE, initialLoadSize = LIST_PAGE_SIZE, enablePlaceholders = false)) {
                newMatchesSource(id, onTotal)
            }.flow

        internal fun newMatchesSource(
            id: String,
            onTotal: ((Int) -> Unit)? = null,
        ): OffsetPagingSource<StoryCard> =
            OffsetPagingSource(key = { it.activityKey }, onCount = onTotal) { limit, offset ->
                errors.call("subscriptions.matches") {
                    val page = api.getMatches(id, limit, offset)
                    OffsetPage(page.items.map { it.toMatchCard() }, page.hasNext, page.count)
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
                // The count line already tells the user what is shown, so a disagreement is only logged.
                if (head.matchedCount <= WINDOW_STORY_CAP && window.count != head.matchedCount) {
                    reporter.recordNonFatal(IllegalStateException("window page count differs from matched_count"))
                }
                while (true) {
                    stories += window.items.map { it.toMatchCard() }
                    if (!window.hasNext || window.items.isEmpty() || stories.size >= WINDOW_STORY_CAP) break
                    window = api.getWindowMatches(subscriptionId, windowId, MAX_PAGE_LIMIT, stories.size)
                }
                WindowMatches(head, stories.take(WINDOW_STORY_CAP))
            }
    }
