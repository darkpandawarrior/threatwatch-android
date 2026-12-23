package io.github.darkpandawarrior.threatwatch.core.domain

import androidx.paging.PagingData
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WindowSample
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.NotificationDevice
import io.github.darkpandawarrior.threatwatch.core.model.PushWindow
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

data class FeedQuery(
    val sectionKey: String? = null,
    val text: String = "",
    val filters: FeedFilters = FeedFilters(),
)

/** Stories matched by one sent push, with the window that produced them. */
data class WindowMatches(
    val window: PushWindow,
    val stories: List<StoryCard>,
)

interface NewsRepository {
    /**
     * The stories of [query], paged. With [onTotal], the server's `count` for this list goes there instead of to
     * [feedTotal], so a second list on screen does not overwrite the main feed's total.
     */
    fun feed(
        query: FeedQuery,
        onTotal: ((Int) -> Unit)? = null,
    ): Flow<PagingData<StoryCard>>

    /** How many stories the latest [feed] query without its own callback matches in total, or null before the first page lands. */
    val feedTotal: StateFlow<Int?>

    suspend fun sections(): Outcome<List<Section>>

    /**
     * For the home screen widget, which anyone can read without unlocking the phone's app lock: fetches the first page
     * and returns at most [limit] of its stories that are marked TLP CLEAR or GREEN. A missing or unknown marking is
     * left out. The page also replaces the saved copy of the feed, unless an open list is showing it;
     * the answer is the server's either way. Null only when the server could not be reached, so there is something to
     * retry. Never touches [feedTotal].
     */
    suspend fun widgetHead(limit: Int): List<StoryCard>?

    suspend fun story(key: String): Outcome<Story>

    /** The newest [limit] stories whose text holds [text], and how many the server says there are. Saves nothing. */
    suspend fun search(
        text: String,
        limit: Int,
    ): Outcome<CardSample>

    /**
     * For sign-out, once the session has ended: deletes the saved feed, its resume key and the opened stories. A
     * request already on its way when this is called saves nothing when its answer comes back.
     */
    suspend fun clearCache()

    /** [prefix] is the starts-with text typed so far; blank means unfiltered. */
    suspend fun filterOptions(
        field: FilterField,
        prefix: String = "",
    ): Outcome<List<FilterOption>>
}

interface SubscriptionRepository {
    fun subscriptions(): Flow<PagingData<Subscription>>

    suspend fun get(id: String): Outcome<Subscription>

    /** The newest known server copy, again after every write. Null until the subscription has been loaded. */
    fun observe(id: String): Flow<Subscription?>

    /**
     * Reads the list again when the next run of a known subscription has passed, so no screen is left counting
     * down to the past. Call it on resume, on return to a screen and as the minutes pass: one read answers for
     * every subscription that is due, and a server that keeps sending an old time is asked less and less often.
     */
    suspend fun refreshDue(now: Instant)

    suspend fun create(draft: SubscriptionDraft): Outcome<Subscription>

    suspend fun update(
        id: String,
        patch: SubscriptionPatch,
    ): Outcome<Subscription>

    suspend fun delete(id: String): Outcome<Unit>

    /**
     * Live preview of the stories matching the saved filters now. [onTotal] receives the server's `count` with
     * every page.
     */
    fun matches(
        id: String,
        onTotal: ((Int) -> Unit)? = null,
    ): Flow<PagingData<StoryCard>>

    suspend fun match(
        id: String,
        key: String,
    ): Outcome<Story>

    /**
     * Opened from a push. A window holds at most 200 stories (server cap), so implementations
     * load every page (at most four calls) and return them together with the window.
     */
    suspend fun windowMatches(
        subscriptionId: String,
        windowId: String,
    ): Outcome<WindowMatches>
}

/** The first cards of a filtered range and how many stories the server says it holds. */
data class CardSample(
    val cards: List<StoryCard>,
    val serverCount: Int,
)

/** Reads made to say something about stories, not to list them. */
interface InsightRepository {
    /** The newest stories fitting [filters] that were published from [from] to [to]: at most [pages] requests of 50. */
    suspend fun cardsIn(
        filters: SubscriptionFilters,
        from: Instant,
        to: Instant,
        pages: Int = 1,
    ): Outcome<CardSample>

    /** The stories published from [from] to [to] with their names, newest first: at most 200 of them. */
    suspend fun storiesIn(
        from: Instant,
        to: Instant,
    ): Outcome<WindowSample>

    /** Every subscription, or a failure: from part of the list something watched could look unwatched. */
    suspend fun allSubscriptions(): Outcome<List<Subscription>>
}

interface DeviceRepository {
    /** Registers or refreshes this phone's FCM token. */
    suspend fun register(token: String): Outcome<NotificationDevice>

    /** Revokes the device registered earlier; a no-op success when none is registered. */
    suspend fun revoke(endedSessionToken: String? = null): Outcome<Unit>
}
