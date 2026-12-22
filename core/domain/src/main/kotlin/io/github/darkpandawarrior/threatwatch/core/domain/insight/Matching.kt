package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters

/** One filter field a story satisfies, with the values in the story's spelling. */
data class FieldMatch(
    val field: FilterField,
    val values: List<String>,
)

sealed interface MatchResult {
    /** Every field in use has a value the story carries. [on] is empty when no field is in use. */
    data class Fits(val on: List<FieldMatch>) : MatchResult

    /** The fields in [on] fit, but the categories could not be checked. */
    data class Unknown(val on: List<FieldMatch>) : MatchResult

    /** A field that could be checked has no value in common with the story. */
    data object DoesNotFit : MatchResult
}

/**
 * Applies the server's rule to one story: values of a field are OR-ed, fields are AND-ed. A story names its
 * section by label only, so [sectionLabels] (section key to label) is needed to check categories.
 */
fun matchStory(
    story: Story,
    filters: SubscriptionFilters,
    sectionLabels: Map<String, String>?,
): MatchResult {
    val matched = mutableListOf<FieldMatch>()
    var unchecked = false
    for (field in FilterField.entries) {
        val wanted = filters[field]
        if (wanted.isEmpty()) continue
        val entity = EntityField.entries.firstOrNull { it.filter == field }
        val common =
            if (entity == null) {
                categoryMatch(story.sectionLabel, wanted, sectionLabels)
            } else {
                val keys = wanted.mapNotNull(::valueKey).toSet()
                story.valuesOf(entity).filter { valueKey(it) in keys }
            }
        when {
            common == null -> unchecked = true
            common.isEmpty() -> return MatchResult.DoesNotFit
            else -> matched += FieldMatch(field, common)
        }
    }
    return if (unchecked) MatchResult.Unknown(matched) else MatchResult.Fits(matched)
}

/** The story's section if it is one of the [wanted] keys, empty if it is not, null when that cannot be told. */
private fun categoryMatch(
    sectionLabel: String,
    wanted: List<String>,
    labels: Map<String, String>?,
): List<String>? {
    val label = valueKey(sectionLabel) ?: return null
    val keys = labels.orEmpty().filterValues { valueKey(it) == label }.keys
    val selected = keys.count { it in wanted }
    return when {
        keys.isEmpty() -> null
        selected == keys.size -> listOf(sectionLabel)
        selected == 0 -> emptyList()
        else -> null
    }
}
