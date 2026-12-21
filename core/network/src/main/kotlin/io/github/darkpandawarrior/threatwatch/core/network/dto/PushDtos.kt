package io.github.darkpandawarrior.threatwatch.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The FCM message as the backend sends it. On Android the `data` map arrives as string values, so
 * `matched_count` is a string here although [WindowDto.matchedCount] is a number.
 */
@Serializable
data class PushPayloadDto(
    val title: String,
    val body: String,
    val data: PushDataDto,
)

@Serializable
data class PushDataDto(
    @SerialName("window_id") val windowId: String,
    @SerialName("subscription_id") val subscriptionId: String,
    @SerialName("matched_count") val matchedCount: String,
)
