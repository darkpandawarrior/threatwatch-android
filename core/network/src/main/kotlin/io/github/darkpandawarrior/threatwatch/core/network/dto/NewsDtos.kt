package io.github.darkpandawarrior.threatwatch.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SectionsDto(val items: List<SectionDto>)

@Serializable
data class SectionDto(val key: String, val label: String)

@Serializable
data class FilterOptionsDto(val items: List<FilterOptionDto>)

/** Send [value] in a subscription filter, show [label] to the user. */
@Serializable
data class FilterOptionDto(val value: String, val label: String)

/** The short form (`is_expand=false`): what a list row needs. */
@Serializable
data class StoryCardDto(
    @SerialName("activity_key") val activityKey: String,
    val title: String,
    @SerialName("at_a_glance") val atAGlance: String? = null,
    @SerialName("published_ts") val publishedTs: String,
    @SerialName("section_label") val sectionLabel: String,
    @SerialName("read_time_minutes") val readTimeMinutes: Int? = null,
)

/** The full story (`is_expand=true`). Every list is optional on the wire; a missing one decodes to empty. */
@Serializable
data class StoryDto(
    @SerialName("activity_key") val activityKey: String,
    val title: String,
    val summary: String? = null,
    val source: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    val tlp: String? = null,
    @SerialName("is_ransomware") val isRansomware: Boolean = false,
    @SerialName("actor_names") val actorNames: List<String> = emptyList(),
    @SerialName("section_label") val sectionLabel: String,
    val malware: List<String> = emptyList(),
    val tools: List<String> = emptyList(),
    val techniques: List<String> = emptyList(),
    val cves: List<String> = emptyList(),
    val vendors: List<String> = emptyList(),
    val products: List<String> = emptyList(),
    @SerialName("target_sectors") val targetSectors: List<String> = emptyList(),
    @SerialName("target_countries") val targetCountries: List<String> = emptyList(),
    @SerialName("published_ts") val publishedTs: String,
    // The one place the vendor's wire name survives; the Kotlin name is neutral.
    @SerialName("icounter_observation") val analystObservation: String? = null,
    @SerialName("at_a_glance") val atAGlance: String? = null,
    @SerialName("how_the_attack_works") val howTheAttackWorks: String? = null,
    @SerialName("read_time_minutes") val readTimeMinutes: Int? = null,
)
