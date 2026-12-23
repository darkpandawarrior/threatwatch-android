package io.github.darkpandawarrior.threatwatch.core.domain.map

import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.ValueCount
import io.github.darkpandawarrior.threatwatch.core.domain.insight.topValues
import io.github.darkpandawarrior.threatwatch.core.domain.insight.valueKey
import io.github.darkpandawarrior.threatwatch.core.domain.insight.valuesOf
import io.github.darkpandawarrior.threatwatch.core.model.Story

/** How many names of a kind a country shows. */
private const val NAMES_SHOWN = 3

/**
 * One targeted country of a set of stories. [name] is the first spelling met, newest story first, and [spellings]
 * holds every one, so a filter by this country misses none. [place] is null when the map has no position for it.
 */
data class CountryHeat(
    val name: String,
    val spellings: List<String>,
    val place: AtlasCountry?,
    val count: Int,
    /** The section with the most of these stories; a tie goes to the one with the newest story. */
    val category: String,
    val actors: List<ValueCount>,
    val malware: List<ValueCount>,
    val newest: Story,
)

/**
 * The country [spelling] names, matched as [countryHeat] joins spellings. A held [CountryHeat.name] can change when a
 * newer story spells it another way; the country it names does not.
 */
fun List<CountryHeat>.named(spelling: String): CountryHeat? {
    val place = WorldAtlas.find(spelling)
    return firstOrNull { held ->
        if (place != null) held.place?.index == place.index else held.spellings.any { valueKey(it) == valueKey(spelling) }
    }
}

/**
 * Each country [stories] name as a target, most stories first. A story counts once for each country it names,
 * and once only however often it was loaded or however it spells that country twice. Only target countries are
 * read: a story says nothing about where an attack came from.
 */
fun countryHeat(stories: List<Story>): List<CountryHeat> {
    val spellings = LinkedHashMap<String, LinkedHashSet<String>>()
    val held = HashMap<String, MutableList<Story>>()
    val places = HashMap<String, AtlasCountry>()
    for (story in stories.distinctBy { it.activityKey }.sortedByDescending { it.publishedAt }) {
        val named = HashSet<String>()
        for (spelling in story.valuesOf(EntityField.Country)) {
            val place = WorldAtlas.find(spelling)
            val key = place?.let { "#${it.index}" } ?: valueKey(spelling) ?: continue
            if (place != null) places[key] = place
            spellings.getOrPut(key) { LinkedHashSet() }.add(spelling)
            if (named.add(key)) held.getOrPut(key) { mutableListOf() }.add(story)
        }
    }
    return spellings
        .map { (key, spelled) ->
            val about = held.getValue(key)
            CountryHeat(
                name = spelled.first(),
                spellings = spelled.toList(),
                place = places[key],
                count = about.size,
                // Newest first, and maxByOrNull keeps the first of equals.
                category = about.groupBy { it.sectionLabel }.entries.maxByOrNull { it.value.size }!!.key,
                actors = topValues(about, EntityField.Actor).take(NAMES_SHOWN),
                malware = topValues(about, EntityField.Malware).take(NAMES_SHOWN),
                newest = about.first(),
            )
        }.sortedWith(compareByDescending<CountryHeat> { it.count }.thenBy { it.name })
}
