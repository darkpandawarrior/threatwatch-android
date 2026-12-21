package io.github.darkpandawarrior.threatwatch.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterDeviceRequest(
    /** `ios`, `android` or `web`. */
    val platform: String,
    @SerialName("fcm_token") val fcmToken: String,
    @SerialName("device_label") val deviceLabel: String? = null,
)

@Serializable
data class NotificationDeviceDto(
    val id: String,
    val platform: String,
    @SerialName("device_label") val deviceLabel: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("revoked_at") val revokedAt: String? = null,
)

/** Body of `DELETE /notification-devices/{id}`: `{"status":"revoked"}`. */
@Serializable
data class RevokeDeviceResponse(val status: String)
