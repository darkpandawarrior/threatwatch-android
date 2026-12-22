package io.github.darkpandawarrior.threatwatch.core.model

import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * [FeedFilters] as one JSON string, for a navigation argument. Equal filters give equal strings (sets and fields
 * are written in declaration order), so two routes can be compared as text.
 */
object FeedFiltersCodec {
    fun encode(filters: FeedFilters): String =
        Json.encodeToString(
            Wire.serializer(),
            Wire(
                ransomware = filters.ransomware,
                tlp = filters.tlp.sorted().map { it.name },
                confidence = filters.confidence.sorted().map { it.name },
                within = (filters.published as? PublishedRange.Within)?.duration?.toString(),
                from = (filters.published as? PublishedRange.Between)?.from?.toString(),
                to = (filters.published as? PublishedRange.Between)?.to?.toString(),
                between = filters.published is PublishedRange.Between,
                entities =
                    FilterField.entries
                        .filter { filters.entities[it].isNotEmpty() }
                        .associate { it.wireName to filters.entities[it] },
                cves = filters.cves,
            ),
        )

    /** Null for anything [encode] did not write. */
    fun decode(raw: String): FeedFilters? =
        try {
            val wire = Json.decodeFromString(Wire.serializer(), raw)
            FeedFilters(
                ransomware = wire.ransomware,
                tlp = wire.tlp.map(Tlp::valueOf).toSet(),
                confidence = wire.confidence.map(Confidence::valueOf).toSet(),
                published =
                    when {
                        wire.within != null -> PublishedRange.Within(Duration.parse(wire.within))
                        wire.between -> PublishedRange.Between(wire.from?.let(Instant::parse), wire.to?.let(Instant::parse))
                        else -> PublishedRange.AnyTime
                    },
                entities =
                    SubscriptionFilters(
                        wire.entities.entries.associate { (name, values) -> requireNotNull(FilterField.fromWireName(name)) to values },
                    ),
                cves = wire.cves,
            )
        } catch (_: IllegalArgumentException) {
            // SerializationException is one of these, and so are the enum and field lookups.
            null
        } catch (_: DateTimeException) {
            null
        }

    @Serializable
    private data class Wire(
        val ransomware: Boolean? = null,
        val tlp: List<String> = emptyList(),
        val confidence: List<String> = emptyList(),
        val within: String? = null,
        val from: String? = null,
        val to: String? = null,
        val between: Boolean = false,
        val entities: Map<String, List<String>> = emptyMap(),
        val cves: List<String> = emptyList(),
    )
}
