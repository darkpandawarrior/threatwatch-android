package io.github.darkpandawarrior.threatwatch.core.model

/** A category in the feed's section dropdown. */
data class Section(
    val key: String,
    val label: String,
)

/** The nine fields a subscription can filter on. [wireName] is the API's field name. */
enum class FilterField(val wireName: String) {
    Categories("categories"),
    Actors("actors"),
    RansomwareFamilies("ransomware_families"),
    Products("products"),
    Vendors("vendors"),
    Tools("tools"),
    Techniques("techniques"),
    TargetSectors("target_sectors"),
    TargetCountries("target_countries"),
    ;

    companion object {
        fun fromWireName(name: String): FilterField? = entries.firstOrNull { it.wireName == name }
    }
}

/** One choice in a filter dropdown: send [value], show [label]. */
data class FilterOption(
    val value: String,
    val label: String,
)

/**
 * The selected values per filter field. Values inside one field are OR-ed, different fields are
 * AND-ed (server rule), so an absent field and an empty list mean the same thing.
 */
data class SubscriptionFilters(
    val values: Map<FilterField, List<String>> = emptyMap(),
) : java.io.Serializable {
    /** True when no field has a value, i.e. the server would reject it. */
    val isEmpty: Boolean get() = values.values.all { it.isEmpty() }

    operator fun get(field: FilterField): List<String> = values[field].orEmpty()

    /** A copy with [field] replaced by [selected]; an empty list removes the field. */
    fun with(
        field: FilterField,
        selected: List<String>,
    ): SubscriptionFilters =
        SubscriptionFilters(
            if (selected.isEmpty()) values - field else values + (field to selected),
        )
}
