package io.github.darkpandawarrior.threatwatch.core.domain

import androidx.paging.PagingData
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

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
    fun feed(query: FeedQuery): Flow<PagingData<StoryCard>>

    /** How many stories the latest [feed] query matches in total (the server's `count`), or null before the first page lands. */
    val feedTotal: StateFlow<Int?>

    suspend fun sections(): Outcome<List<Section>>

    /** The first [limit] stories of the saved copy of the feed, newest first; empty when nothing is saved. Never touches the network. */
    suspend fun cachedHead(limit: Int): List<StoryCard>

    /**
     * Fetches the first page and replaces the saved copy, exactly like a pull to refresh, unless the copy is still fresh.
     * True when the saved copy is fresh afterwards, false when the server could not be reached. For the widget's worker.
     */
    suspend fun refreshHead(): Boolean

    suspend fun story(key: String): Outcome<Story>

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

    suspend fun create(draft: SubscriptionDraft): Outcome<Subscription>

    suspend fun update(
        id: String,
        patch: SubscriptionPatch,
    ): Outcome<Subscription>

    suspend fun delete(id: String): Outcome<Unit>

    /** Live preview of the stories matching the saved filters now. */
    fun matches(id: String): Flow<PagingData<StoryCard>>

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

interface DeviceRepository {
    /** Registers or refreshes this phone's FCM token. */
    suspend fun register(token: String): Outcome<NotificationDevice>

    /** Revokes the device registered earlier; a no-op success when none is registered. */
    suspend fun revoke(): Outcome<Unit>
}
