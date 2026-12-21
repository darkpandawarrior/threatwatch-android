package io.github.darkpandawarrior.threatwatch.core.model

import java.time.Instant
import java.time.ZoneId

data class Subscription(
    val id: String,
    val name: String,
    val filters: SubscriptionFilters,
    val cadence: Cadence,
    val timezone: ZoneId,
    /** Null for realtime subscriptions or when the server has not scheduled one. */
    val nextFireAt: Instant?,
    val isPaused: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** The time range and result of one cron run that sent a push. */
data class PushWindow(
    val id: String,
    val start: Instant,
    val end: Instant,
    val matchedCount: Int,
    val sentAt: Instant?,
)

enum class DevicePlatform(val wireName: String) {
    Android("android"),
    Ios("ios"),
    Web("web"),
}

data class NotificationDevice(
    val id: String,
    val platform: DevicePlatform,
    val label: String?,
    val revokedAt: Instant?,
) {
    val isActive: Boolean get() = revokedAt == null
}
