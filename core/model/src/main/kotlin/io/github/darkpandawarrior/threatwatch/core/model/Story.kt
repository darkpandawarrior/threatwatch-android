package io.github.darkpandawarrior.threatwatch.core.model

import java.time.Instant

/** Traffic Light Protocol marking of a story. Unrecognised wire values map to [Unknown]. */
enum class Tlp {
    Clear,
    Green,
    Amber,
    AmberStrict,
    Red,
    Unknown,
    ;

    companion object {
        /** Case-insensitive; tolerates `AMBER+STRICT`, `amber-strict` and `Amber Strict`. */
        fun parse(raw: String?): Tlp {
            val key = raw?.filter { it.isLetter() }?.lowercase() ?: return Unknown
            return when (key) {
                "clear", "white" -> Clear
                "green" -> Green
                "amber" -> Amber
                "amberstrict" -> AmberStrict
                "red" -> Red
                else -> Unknown
            }
        }
    }
}

/** The compact form shown in lists, feeds and match previews. */
data class StoryCard(
    val activityKey: String,
    val title: String,
    val atAGlance: String,
    val publishedAt: Instant,
    val sectionLabel: String,
    val readTimeMinutes: Int,
)

/** A full story as returned when the feed is expanded or a single story is opened. */
data class Story(
    val activityKey: String,
    val title: String,
    val summary: String,
    val source: String,
    val sourceUrl: String?,
    val tlp: Tlp,
    val isRansomware: Boolean,
    val actorNames: List<String>,
    val sectionLabel: String,
    val malware: List<String>,
    val tools: List<String>,
    val techniques: List<String>,
    val cves: List<String>,
    val vendors: List<String>,
    val products: List<String>,
    val targetSectors: List<String>,
    val targetCountries: List<String>,
    val publishedAt: Instant,
    val analystObservation: String?,
    val atAGlance: String,
    val howTheAttackWorks: String?,
    val readTimeMinutes: Int,
) {
    fun toCard(): StoryCard =
        StoryCard(
            activityKey = activityKey,
            title = title,
            atAGlance = atAGlance,
            publishedAt = publishedAt,
            sectionLabel = sectionLabel,
            readTimeMinutes = readTimeMinutes,
        )
}
