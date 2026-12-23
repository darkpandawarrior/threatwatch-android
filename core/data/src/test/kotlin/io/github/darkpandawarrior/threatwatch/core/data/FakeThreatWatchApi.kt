package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.CreateSubscriptionRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.FilterOptionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.NotificationDeviceDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.RegisterDeviceRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.RevokeDeviceResponse
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import kotlinx.serialization.json.JsonObject
import retrofit2.Response

/** One recorded `getFeed` call: what the paging source asked for. */
data class FeedCall(val limit: Int?, val offset: Int?, val sectionKeys: List<String>?, val q: String?)

/**
 * A hand-written fake (not a mock): the feed serves [stories] with real offset/limit/has_next semantics,
 * and any call can be made to throw by setting [failure]. Endpoints the news side never calls fail loudly.
 */
class FakeThreatWatchApi(var stories: List<StoryCardDto> = emptyList()) : ThreatWatchApi {
    val feedCalls = mutableListOf<FeedCall>()
    var failure: Throwable? = null
    var sections: List<SectionDto> = emptyList()
    var story: StoryDto? = null

    /** Runs once a page of the feed is made and before it is handed over, with the page's offset. */
    var afterFeed: suspend (offset: Int) -> Unit = {}

    /** Runs once a story is found and before it is handed over. */
    var afterStory: suspend () -> Unit = {}

    /** The marking each story carries in the expanded feed; CLEAR where none is given. */
    val tlps = mutableMapOf<String, String?>()

    override suspend fun getFeed(
        limit: Int?,
        offset: Int?,
        sectionKeys: List<String>?,
        actorNames: List<String>?,
        malware: List<String>?,
        tools: List<String>?,
        techniques: List<String>?,
        cves: List<String>?,
        vendors: List<String>?,
        products: List<String>?,
        targetSectors: List<String>?,
        targetCountries: List<String>?,
        sources: List<String>?,
        confidence: List<String>?,
        tlp: List<String>?,
        isRansomware: Boolean?,
        hasActor: Boolean?,
        publishedFrom: String?,
        publishedTo: String?,
        q: String?,
    ): PageDto<StoryCardDto> {
        feedCalls += FeedCall(limit, offset, sectionKeys, q)
        failure?.let { throw it }
        val from = (offset ?: 0).coerceAtMost(stories.size)
        val to = (from + (limit ?: stories.size)).coerceAtMost(stories.size)
        val page =
            PageDto(
            count = stories.size,
            page = 1,
            size = to - from,
            totalPages = 1,
            limit = limit ?: 0,
            offset = from,
            hasNext = to < stories.size,
            hasPrevious = from > 0,
            items = stories.subList(from, to),
        )
        afterFeed(from)
        return page
    }

    override suspend fun getSections(sort: String?): SectionsDto = failure?.let { throw it } ?: SectionsDto(sections)

    override suspend fun getStory(activityKey: String): StoryDto {
        failure?.let { throw it }
        return checkNotNull(story).also { afterStory() }
    }

    override suspend fun getFilterOptions(
        field: String,
        sort: String?,
        q: String?,
    ): FilterOptionsDto = failure?.let { throw it } ?: FilterOptionsDto(emptyList())

    override suspend fun getFeedExpanded(
        limit: Int?,
        offset: Int?,
        sectionKeys: List<String>?,
        q: String?,
        publishedFrom: String?,
        publishedTo: String?,
    ): PageDto<StoryDto> {
        val cards = getFeed(limit, offset, sectionKeys, null, null, null, null, null, null, null, null, null, null, null, null, null, null, publishedFrom, publishedTo, q)
        val full =
            cards.items.map {
                StoryDto(activityKey = it.activityKey, title = it.title, sectionLabel = it.sectionLabel, publishedTs = it.publishedTs, tlp = tlps.getOrDefault(it.activityKey, "Clear"))
            }
        return PageDto(cards.count, cards.page, cards.size, cards.totalPages, cards.limit, cards.offset, cards.hasNext, cards.hasPrevious, items = full)
    }

    override suspend fun getStoryCard(activityKey: String): StoryCardDto = unused()

    override suspend fun registerDevice(body: RegisterDeviceRequest): NotificationDeviceDto = unused()

    override suspend fun revokeDevice(
        deviceId: String,
        authorization: String?,
    ): RevokeDeviceResponse = unused()

    override suspend fun getSubscriptions(limit: Int?, offset: Int?): PageDto<SubscriptionDto> = unused()

    override suspend fun createSubscription(body: CreateSubscriptionRequest): SubscriptionDto = unused()

    override suspend fun patchSubscription(id: String, body: JsonObject): SubscriptionDto = unused()

    override suspend fun deleteSubscription(id: String): Response<Unit> = unused()

    override suspend fun getMatches(id: String, limit: Int?, offset: Int?): PageDto<StoryCardDto> = unused()

    override suspend fun getMatchedStory(id: String, activityKey: String): StoryDto = unused()

    override suspend fun getWindowMatches(id: String, windowId: String, limit: Int?, offset: Int?): WindowMatchesDto = unused()

    private fun unused(): Nothing = error("not used by the news side")
}

fun cardDto(
    n: Int,
    section: String = "Ransomware",
) = StoryCardDto(
    activityKey = "story-$n",
    title = "Story $n",
    atAGlance = "Glance $n",
    publishedTs = "2026-12-20T10:00:00Z",
    sectionLabel = section,
    readTimeMinutes = 3,
)
