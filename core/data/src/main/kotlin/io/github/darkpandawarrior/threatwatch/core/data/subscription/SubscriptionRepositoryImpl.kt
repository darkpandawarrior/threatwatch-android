package io.github.darkpandawarrior.threatwatch.core.data.subscription

import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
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
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.core.network.dto.CreateSubscriptionRequest
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCallEmpty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import java.time.Duration
import java.time.Instant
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

/** After a passed run is asked about, the next ask waits this long, then twice as long each time, to an hour. */
private val DUE_WAIT = Duration.ofMinutes(1)
private val DUE_LONGEST_WAIT = Duration.ofHours(1)
private const val DUE_DOUBLINGS = 6

@Singleton
class SubscriptionRepositoryImpl
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val cache: SubscriptionCache,
        private val errors: SubscriptionErrorSink,
        @ApplicationScope private val scope: CoroutineScope,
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
        private suspend fun fetch(id: String): Outcome<Subscription> =
            when (val walk = allSubscriptions(until = { it.id == id }, page = ::listPage)) {
                is Outcome.Failure -> walk
                is Outcome.Success -> walk.value.firstOrNull { it.id == id }?.let { Outcome.Success(it) } ?: Outcome.Failure(DataError.NotFound)
            }

        /** What was last asked about one passed time, and how often the answer was still that time. */
        private data class DueAsk(
            val fireAt: Instant,
            val askedAt: Instant,
            val unmoved: Int,
        )

        private val dueAsks = mutableMapOf<String, DueAsk>()
        private val dueLock = Mutex()

        override suspend fun refreshDue(now: Instant) =
            dueLock.withLock {
                val due = cache.state.value.values.filter { isDue(it, now) }
                if (due.isEmpty()) return@withLock
                due.forEach { dueAsks[it.id] = DueAsk(it.nextFireAt!!, now, unmovedSoFar(it)) }
                // One walk answers for all of them, and stops as soon as the last one has been read.
                val missing = due.mapTo(HashSet()) { it.id }
                val walk =
                    allSubscriptions(
                        until = {
                            missing.remove(it.id)
                            missing.isEmpty()
                        },
                        page = ::listPage,
                    )
                // A read that failed says nothing about the server's times: the same wait again.
                if (walk is Outcome.Failure) return@withLock
                due.filter { cache[it.id]?.nextFireAt == it.nextFireAt }
                    .forEach { dueAsks[it.id] = DueAsk(it.nextFireAt!!, now, unmovedSoFar(it) + 1) }
                if (due.any { held -> cache[held.id]?.let { rowChanged(held, it) } == true }) invalidateLists()
            }

        /** Passed, and not asked about too recently. A new time is asked about as soon as it passes. */
        private fun isDue(
            subscription: Subscription,
            now: Instant,
        ): Boolean {
            val fireAt = subscription.nextFireAt ?: return false
            if (subscription.isPaused || fireAt.isAfter(now)) return false
            val asked = dueAsks[subscription.id]?.takeIf { it.fireAt == fireAt } ?: return true
            val wait = DUE_WAIT.multipliedBy(1L shl (asked.unmoved - 1).coerceIn(0, DUE_DOUBLINGS))
            return !now.isBefore(asked.askedAt + minOf(wait, DUE_LONGEST_WAIT))
        }

        private fun unmovedSoFar(subscription: Subscription): Int = dueAsks[subscription.id]?.takeIf { it.fireAt == subscription.nextFireAt }?.unmoved ?: 0

        override suspend fun create(draft: SubscriptionDraft): Outcome<Subscription> {
            draft.validate().firstOrNull()?.let { return Outcome.Failure(it.toValidation()) }
            val body = draft.toCreateRequest() ?: return Outcome.Failure(DataError.Validation("cadence", "Incomplete cadence"))
            return boundedWrite { createOnce(draft, body) }
        }

        /**
         * The API has no idempotency key, so a create whose answer was lost is looked for before it is sent again.
         * Holds the ids already known when it was sent: an older twin of the draft is not the lost one.
         */
        private val unanswered = ConcurrentHashMap<SubscriptionDraft, Set<String>>()

        private suspend fun createOnce(
            draft: SubscriptionDraft,
            body: CreateSubscriptionRequest,
        ): Outcome<Subscription> {
            val earlier = unanswered[draft]
            if (earlier != null) {
                when (val found = findCreated(draft, earlier)) {
                    is Outcome.Failure -> return found
                    is Outcome.Success -> found.value?.let { return settled(draft, it) }
                }
            }
            val known = earlier ?: cache.state.value.keys
            // Noted before it goes: a send that is given up on leaves no result to note it from.
            unanswered[draft] = known
            val result = errors.call("subscriptions.create") { api.createSubscription(body).toModel() }
            if (result is Outcome.Success) return settled(draft, result.value)
            if (result is Outcome.Failure && result.error.hidesTheOutcome()) {
                findCreated(draft, known).getOrNull()?.let { return settled(draft, it) }
            } else if (earlier == null) {
                unanswered.remove(draft)
            }
            return result
        }

        private suspend fun findCreated(
            draft: SubscriptionDraft,
            known: Set<String>,
        ): Outcome<Subscription?> {
            fun isLost(it: Subscription) = it.id !in known && it.isFrom(draft)
            return when (val walk = allSubscriptions(until = ::isLost, page = ::listPage)) {
                is Outcome.Failure -> walk
                is Outcome.Success -> Outcome.Success(walk.value.firstOrNull(::isLost))
            }
        }

        private fun settled(
            draft: SubscriptionDraft,
            subscription: Subscription,
        ): Outcome<Subscription> {
            unanswered.remove(draft)
            onWritten(subscription, listChanged = true)
            return Outcome.Success(subscription)
        }

        private fun Subscription.isFrom(draft: SubscriptionDraft): Boolean =
            name.trim() == draft.name.trim() &&
                cadence == draft.toCadence() &&
                timezone == draft.timezone &&
                FilterField.entries.all { filters[it].toSet() == draft.filters[it].toSet() }

        /** How long a save may take, everything it asks the server for included. Tests shorten it. */
        internal var writeLimit = 20.seconds

        /**
         * A write runs in the app's scope: a screen that is left cannot cancel it half way. It is given up after
         * [writeLimit] whatever the transport is doing, since the read timeout never fires on a reply that trickles
         * in, and the editor holds Back until this answers. The server may still have applied it.
         */
        private suspend fun <T> boundedWrite(write: suspend () -> Outcome<T>): Outcome<T> =
            scope.async { withTimeoutOrNull(writeLimit) { write() } ?: Outcome.Failure(DataError.Network.Timeout) }.await()

        override suspend fun update(
            id: String,
            patch: SubscriptionPatch,
        ): Outcome<Subscription> {
            val body = patch.toJson()
            // Nothing to send (an editor save with no changes, or only the ignored pause flag).
            if (body.isEmpty()) return get(id)
            return boundedWrite { patchWith(id, body) }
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
