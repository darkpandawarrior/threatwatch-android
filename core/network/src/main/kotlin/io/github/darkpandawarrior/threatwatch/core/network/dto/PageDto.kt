package io.github.darkpandawarrior.threatwatch.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The paging envelope every list endpoint shares (feed, subscriptions, matches). */
@Serializable
data class PageDto<T>(
    val count: Int,
    val page: Int,
    val size: Int,
    @SerialName("total_pages") val totalPages: Int,
    val limit: Int,
    val offset: Int,
    @SerialName("has_next") val hasNext: Boolean,
    @SerialName("has_previous") val hasPrevious: Boolean,
    /** Only the feed sends this. */
    @SerialName("is_expand") val isExpand: Boolean? = null,
    val items: List<T>,
)

/** Endpoint 13: the paging envelope plus the saved notification window. */
@Serializable
data class WindowMatchesDto(
    val count: Int,
    val page: Int,
    val size: Int,
    @SerialName("total_pages") val totalPages: Int,
    val limit: Int,
    val offset: Int,
    @SerialName("has_next") val hasNext: Boolean,
    @SerialName("has_previous") val hasPrevious: Boolean,
    val window: WindowDto,
    val items: List<StoryCardDto>,
)

@Serializable
data class WindowDto(
    val id: String,
    @SerialName("window_start_at") val windowStartAt: String,
    @SerialName("window_end_at") val windowEndAt: String,
    /** A number here, but a string in the push payload, where every FCM data value is a string. */
    @SerialName("matched_count") val matchedCount: Int,
    @SerialName("sent_at") val sentAt: String,
)
