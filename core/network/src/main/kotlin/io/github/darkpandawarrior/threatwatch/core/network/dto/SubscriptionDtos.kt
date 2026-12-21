package io.github.darkpandawarrior.threatwatch.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A saved subscription. Strings stay strings at the wire layer (`cadence`, `cadence_time`, timestamps);
 * the data layer parses them into model types so a bad value fails in one place.
 *
 * Note the response names (`actors`, `ransomware_families`) differ from the feed query names
 * (`actor_names`, `malware`) for the same concepts.
 */
@Serializable
data class SubscriptionDto(
    val id: String,
    val name: String,
    val categories: List<String> = emptyList(),
    val actors: List<String> = emptyList(),
    @SerialName("ransomware_families") val ransomwareFamilies: List<String> = emptyList(),
    val products: List<String> = emptyList(),
    val tools: List<String> = emptyList(),
    val techniques: List<String> = emptyList(),
    val vendors: List<String> = emptyList(),
    @SerialName("target_sectors") val targetSectors: List<String> = emptyList(),
    @SerialName("target_countries") val targetCountries: List<String> = emptyList(),
    val cadence: String,
    @SerialName("cadence_minute") val cadenceMinute: Int? = null,
    @SerialName("cadence_time") val cadenceTime: String? = null,
    @SerialName("cadence_day_of_week") val cadenceDayOfWeek: Int? = null,
    @SerialName("cadence_day_of_month") val cadenceDayOfMonth: Int? = null,
    @SerialName("cadence_month") val cadenceMonth: Int? = null,
    val timezone: String = "UTC",
    @SerialName("next_fire_at") val nextFireAt: String? = null,
    @SerialName("is_paused") val isPaused: Boolean = false,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

/**
 * POST body. A null cadence field is omitted from the JSON (explicitNulls = false), which is what the
 * "must be unset" column of the cadence table needs.
 */
@Serializable
data class CreateSubscriptionRequest(
    val name: String,
    val categories: List<String>? = null,
    val actors: List<String>? = null,
    @SerialName("ransomware_families") val ransomwareFamilies: List<String>? = null,
    val products: List<String>? = null,
    val tools: List<String>? = null,
    val techniques: List<String>? = null,
    val vendors: List<String>? = null,
    @SerialName("target_sectors") val targetSectors: List<String>? = null,
    @SerialName("target_countries") val targetCountries: List<String>? = null,
    val cadence: String,
    @SerialName("cadence_minute") val cadenceMinute: Int? = null,
    @SerialName("cadence_time") val cadenceTime: String? = null,
    @SerialName("cadence_day_of_week") val cadenceDayOfWeek: Int? = null,
    @SerialName("cadence_day_of_month") val cadenceDayOfMonth: Int? = null,
    @SerialName("cadence_month") val cadenceMonth: Int? = null,
    val timezone: String? = null,
)
