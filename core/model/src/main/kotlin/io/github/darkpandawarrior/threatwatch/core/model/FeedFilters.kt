package io.github.darkpandawarrior.threatwatch.core.model

import java.io.Serializable
import java.time.Duration
import java.time.Instant

/** A story's confidence rating. The feed filters on it, but no payload carries it back (see API_NOTES). */
enum class Confidence(val wireName: String) {
    High("High"),
    Medium("Medium"),
    Low("Low"),
}

/** When a story was published. */
sealed interface PublishedRange : Serializable {
    data object AnyTime : PublishedRange

    /** The last [duration] counted back from the moment the list is loaded, so a refresh moves the window. */
    data class Within(val duration: Duration) : PublishedRange

    /** Fixed bounds, both inclusive. A null end is open. */
    data class Between(val from: Instant? = null, val to: Instant? = null) : PublishedRange
}

/**
 * What the feed is narrowed by, on top of the section and the search text. Values of one field are OR-ed and
 * different fields are AND-ed (server rule). The default narrows nothing.
 *
 * Serializable so a ViewModel can keep it in `SavedStateHandle` as it is.
 */
data class FeedFilters(
    /** True for ransomware stories only, false to leave them out, null for both. */
    val ransomware: Boolean? = null,
    /** [Tlp.Unknown] is not something the server can be asked for, so it is ignored. */
    val tlp: Set<Tlp> = emptySet(),
    val confidence: Set<Confidence> = emptySet(),
    val published: PublishedRange = PublishedRange.AnyTime,
    /** The `filter-options` backed fields. Categories apply only while no single section is selected. */
    val entities: SubscriptionFilters = SubscriptionFilters(),
    /** Vulnerability ids. Apart from [entities] because a subscription cannot filter on them. */
    val cves: List<String> = emptyList(),
) : Serializable {
    /** One per value a user can remove: the number on the filter button and the chips under it. */
    val activeCount: Int
        get() =
            (if (ransomware != null) 1 else 0) +
                tlp.count { it != Tlp.Unknown } +
                confidence.size +
                (if (published != PublishedRange.AnyTime) 1 else 0) +
                entities.values.values.sumOf { it.size } +
                cves.size

    val isEmpty: Boolean get() = activeCount == 0
}
