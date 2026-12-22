package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What a new subscription starts from. [filters] is keyed by the API's field names; [labels] holds what to show
 * for the values that are keys rather than names.
 */
@Serializable
data class WatchSeed(
    val name: String,
    val filters: Map<String, List<String>>,
    val labels: Map<String, String> = emptyMap(),
)

/** A part of a feed query that a subscription cannot express. */
enum class LeftOut { Cve, Tlp, Confidence, Published, SearchText, Ransomware }

/** [seed] is null when nothing in the query can be watched. */
data class Watch(
    val seed: WatchSeed?,
    val leftOut: List<LeftOut>,
)

/**
 * Turns what a list is narrowed by into a subscription. A selected section becomes the category. [labels] maps a
 * value to what to call it, which only section keys need.
 */
fun FeedQuery.toWatch(labels: Map<String, String>): Watch {
    val picked = sectionKey?.let { filters.entities.with(FilterField.Categories, listOf(it)) } ?: filters.entities
    val supported = FilterField.entries.associateWith { picked[it] }.filterValues { it.isNotEmpty() }
    val values = supported.values.flatten()
    val names = values.map { labels[it] ?: it }
    val more = names.size - NAMED_VALUES
    val name = names.take(NAMED_VALUES).joinToString() + if (more > 0) " +$more" else ""
    val seed =
        if (values.isEmpty()) {
            null
        } else {
            WatchSeed(name, supported.mapKeys { it.key.wireName }, labels.filterKeys { it in values })
        }
    val leftOut =
        buildList {
            if (filters.cves.isNotEmpty()) add(LeftOut.Cve)
            if (filters.tlp.any { it != Tlp.Unknown }) add(LeftOut.Tlp)
            if (filters.confidence.isNotEmpty()) add(LeftOut.Confidence)
            if (filters.published != PublishedRange.AnyTime) add(LeftOut.Published)
            if (text.isNotBlank()) add(LeftOut.SearchText)
            if (filters.ransomware != null) add(LeftOut.Ransomware)
        }
    return Watch(seed, leftOut)
}

private const val NAMED_VALUES = 2

/** The seed as one string, for a navigation argument. */
fun WatchSeed.encode(): String = Json.encodeToString(WatchSeed.serializer(), this)

/** Null for anything [encode] did not write. */
fun decodeWatchSeed(raw: String): WatchSeed? =
    try {
        Json.decodeFromString(WatchSeed.serializer(), raw)
    } catch (_: IllegalArgumentException) {
        // SerializationException is one of these.
        null
    }

/** The seed's filters as the editor holds them. A field name this version does not know is dropped. */
fun WatchSeed.toFilters(): SubscriptionFilters =
    SubscriptionFilters(
        filters.entries.mapNotNull { (name, values) -> FilterField.fromWireName(name)?.let { it to values } }.toMap(),
    )
