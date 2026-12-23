package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.util.Locale

/** The server's own names: the only things a typed word or a proposed value can be turned into. */
data class Vocabulary(
    val sections: List<Section> = emptyList(),
    val options: Map<FilterField, List<FilterOption>> = emptyMap(),
)

/** AMBER+STRICT, RED and unreadable markings are never read by either writer of a brief. */
val Story.mayBeBriefed: Boolean get() = tlp == Tlp.Clear || tlp == Tlp.Green || tlp == Tlp.Amber

/** One name the server knows: a feed section, or a value of a filter field. */
sealed interface KnownName {
    data class OfSection(val key: String) : KnownName

    data class OfField(val field: FilterField, val value: String) : KnownName
}

private val NOT_A_LETTER = Regex("[^\\p{L}\\p{N}]+")

/** Lower case with every run of punctuation as one space, so "Nation-State" and "nation state" are one name. */
internal fun normalised(raw: String): String = raw.lowercase(Locale.ROOT).replace(NOT_A_LETTER, " ").trim()

/** Everyday words for server names. An entry does nothing unless the server offers its target. */
private val ALIASES =
    mapOf(
        "hospital" to "healthcare",
        "health" to "healthcare",
        "bank" to "finance",
        "banking" to "finance",
        "financial" to "finance",
        "power company" to "energy",
        "electricity" to "energy",
        "utility" to "energy",
        "school" to "education",
        "university" to "education",
        "telecom" to "telecommunications",
        "telco" to "telecommunications",
        "transport" to "transportation",
        "tech" to "technology",
        "usa" to "united states",
        "u s" to "united states",
        "america" to "united states",
        "uk" to "united kingdom",
        "britain" to "united kingdom",
        "vulnerability" to "notable vulnerabilities",
        "vulnerabilities" to "notable vulnerabilities",
        "breach" to "incidents and breaches",
        "breaches" to "incidents and breaches",
        "takedown" to "law enforcement takedowns",
        "takedowns" to "law enforcement takedowns",
        "arrests" to "law enforcement takedowns",
        "law enforcement" to "law enforcement takedowns",
        "supply chain" to "third party supply chain risk",
        "nation state" to "geopolitical nation state watch",
        "geopolitical" to "geopolitical nation state watch",
    )

/** Finds the server name a few typed words stand for. */
class NameIndex(vocabulary: Vocabulary) {
    private val names: Map<String, KnownName> =
        buildMap {
            vocabulary.sections.forEach { section ->
                val name = KnownName.OfSection(section.key)
                putIfAbsent(normalised(section.label), name)
                putIfAbsent(normalised(section.key), name)
            }
            // Field order settles a name two fields share. Categories are the sections above.
            FilterField.entries.filter { it != FilterField.Categories }.forEach { field ->
                vocabulary.options[field].orEmpty().forEach { option ->
                    val name = KnownName.OfField(field, option.value)
                    putIfAbsent(normalised(option.label), name)
                    putIfAbsent(normalised(option.value), name)
                }
            }
            remove("")
        }

    fun find(words: String): KnownName? {
        val typed = normalised(words)
        val forms =
            listOfNotNull(
                typed,
                typed.removeSuffix("s").takeIf { it != typed },
                (typed.removeSuffix("ies") + "y").takeIf { typed.endsWith("ies") },
            )
        return forms.firstNotNullOfOrNull { names[it] ?: ALIASES[it]?.let(names::get) }
    }
}
