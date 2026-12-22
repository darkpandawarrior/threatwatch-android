package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Story
import java.util.Locale

/**
 * The kinds of name a story carries. Declaration order is the tie-break order. [filter] is the field a
 * subscription narrows by, null where it has none.
 */
enum class EntityField(val filter: FilterField?) {
    Actor(FilterField.Actors),
    Malware(FilterField.RansomwareFamilies),
    Cve(null),
    Technique(FilterField.Techniques),
    Vendor(FilterField.Vendors),
    Product(FilterField.Products),
    Tool(FilterField.Tools),
    Sector(FilterField.TargetSectors),
    Country(FilterField.TargetCountries),
}

/** The story's names of one kind, trimmed, without blanks and each once: the first spelling wins. */
fun Story.valuesOf(field: EntityField): List<String> {
    val raw =
        when (field) {
            EntityField.Actor -> actorNames
            EntityField.Malware -> malware
            EntityField.Cve -> cves
            EntityField.Technique -> techniques
            EntityField.Vendor -> vendors
            EntityField.Product -> products
            EntityField.Tool -> tools
            EntityField.Sector -> targetSectors
            EntityField.Country -> targetCountries
        }
    return raw.filter { valueKey(it) != null }.distinctBy(::valueKey).map { it.trim() }
}

/** What makes two spellings the same value; null when blank. */
fun valueKey(raw: String): String? = raw.trim().lowercase(Locale.ROOT).ifEmpty { null }
