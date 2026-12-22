package io.github.darkpandawarrior.threatwatch.core.network

import io.github.darkpandawarrior.threatwatch.core.network.dto.CreateSubscriptionRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.FilterOptionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.NotificationDeviceDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.RegisterDeviceRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.RevokeDeviceResponse
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The 13 endpoints of the news and subscriptions API. Paths are relative: the base URL (including
 * `/api/v1/`) comes from the `BaseUrlProvider` at request time, see `BaseUrlInterceptor`.
 *
 * `is_expand` changes the response shape, so each endpoint it affects is two methods with the flag
 * fixed in the URL. That keeps every return type exact instead of a union.
 *
 * Repeated filter parameters are `List<String>?`: Retrofit repeats the key per value, which the backend
 * reads as "any of these".
 */
interface ThreatWatchApi {

    // 1
    @GET("cyber-news/sections")
    suspend fun getSections(@Query("sort") sort: String? = null): SectionsDto

    // 2
    @GET("cyber-news/filter-options")
    suspend fun getFilterOptions(
        @Query("field") field: String,
        @Query("sort") sort: String? = null,
        @Query("q") q: String? = null,
    ): FilterOptionsDto

    // 3 (cards)
    @GET("cyber-news?is_expand=false")
    suspend fun getFeed(
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
        @Query("section_key") sectionKeys: List<String>? = null,
        @Query("actor_names") actorNames: List<String>? = null,
        @Query("malware") malware: List<String>? = null,
        @Query("tools") tools: List<String>? = null,
        @Query("techniques") techniques: List<String>? = null,
        @Query("cves") cves: List<String>? = null,
        @Query("vendors") vendors: List<String>? = null,
        @Query("products") products: List<String>? = null,
        @Query("target_sectors") targetSectors: List<String>? = null,
        @Query("target_countries") targetCountries: List<String>? = null,
        @Query("source") sources: List<String>? = null,
        @Query("confidence") confidence: List<String>? = null,
        @Query("tlp") tlp: List<String>? = null,
        @Query("is_ransomware") isRansomware: Boolean? = null,
        @Query("has_actor") hasActor: Boolean? = null,
        @Query("published_from") publishedFrom: String? = null,
        @Query("published_to") publishedTo: String? = null,
        @Query("q") q: String? = null,
    ): PageDto<StoryCardDto>

    // 3 (full stories)
    @GET("cyber-news?is_expand=true")
    suspend fun getFeedExpanded(
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
        @Query("section_key") sectionKeys: List<String>? = null,
        @Query("q") q: String? = null,
        @Query("published_from") publishedFrom: String? = null,
        @Query("published_to") publishedTo: String? = null,
    ): PageDto<StoryDto>

    // 4
    @GET("cyber-news/{activity_key}?is_expand=true")
    suspend fun getStory(@Path("activity_key") activityKey: String): StoryDto

    // 4 (card form)
    @GET("cyber-news/{activity_key}?is_expand=false")
    suspend fun getStoryCard(@Path("activity_key") activityKey: String): StoryCardDto

    // 5
    @POST("notification-devices")
    suspend fun registerDevice(@Body body: RegisterDeviceRequest): NotificationDeviceDto

    // 6
    @DELETE("notification-devices/{device_id}")
    suspend fun revokeDevice(
        @Path("device_id") deviceId: String,
        // Only for a revoke after the session has ended; while signed in the interceptor sets the current token.
        @Header("Authorization") authorization: String? = null,
    ): RevokeDeviceResponse

    // 7
    @GET("news-subscriptions")
    suspend fun getSubscriptions(
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
    ): PageDto<SubscriptionDto>

    // 8
    @POST("news-subscriptions")
    suspend fun createSubscription(@Body body: CreateSubscriptionRequest): SubscriptionDto

    /**
     * 9. The body is a [JsonObject] on purpose: PATCH means "only the keys present change", and an empty
     * list means "clear". A data class cannot tell an omitted field from a null one, a JsonObject can.
     * The data layer builds it from a `SubscriptionPatch` diff.
     */
    @PATCH("news-subscriptions/{id}")
    suspend fun patchSubscription(@Path("id") id: String, @Body body: JsonObject): SubscriptionDto

    // 10: 204 No Content. Response<Unit> so a caller sees the status without a body to parse.
    @DELETE("news-subscriptions/{id}")
    suspend fun deleteSubscription(@Path("id") id: String): Response<Unit>

    // 11
    @GET("news-subscriptions/{id}/matches")
    suspend fun getMatches(
        @Path("id") id: String,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
    ): PageDto<StoryCardDto>

    // 12
    @GET("news-subscriptions/{id}/matches/{activity_key}?is_expand=true")
    suspend fun getMatchedStory(
        @Path("id") id: String,
        @Path("activity_key") activityKey: String,
    ): StoryDto

    // 13
    @GET("news-subscriptions/{id}/windows/{window_id}/matches")
    suspend fun getWindowMatches(
        @Path("id") id: String,
        @Path("window_id") windowId: String,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
    ): WindowMatchesDto
}
