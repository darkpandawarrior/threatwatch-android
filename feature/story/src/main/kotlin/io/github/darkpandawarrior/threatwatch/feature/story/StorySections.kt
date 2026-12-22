package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.annotation.StringRes
import io.github.darkpandawarrior.threatwatch.core.model.Story

/**
 * The parts of a story, in reading order. One list drives both the body and the index bar, so they cannot
 * disagree. The names are what is saved for folded sections.
 */
internal enum class StorySection(
    @StringRes val title: Int,
) {
    Indicators(R.string.detail_indicators),
    AtAGlance(R.string.detail_at_a_glance),
    Summary(R.string.detail_summary),
    HowItWorks(R.string.detail_how_it_works),
    AnalystObservation(R.string.detail_analyst_observation),
    Entities(R.string.detail_entities),
    Source(R.string.detail_source),
}

internal enum class IndicatorKind { Plain, Cve, Technique }

internal data class Indicator(
    val text: String,
    val kind: IndicatorKind,
)

/** The things an analyst looks for first: actors, malware, CVEs, techniques. */
internal fun Story.indicators(): List<Indicator> =
    actorNames.map { Indicator(it, IndicatorKind.Plain) } +
        malware.map { Indicator(it, IndicatorKind.Plain) } +
        cves.map { Indicator(it, IndicatorKind.Cve) } +
        techniques.map { Indicator(it, IndicatorKind.Technique) }

/** The tag groups that have something in them, each with its label. */
internal fun Story.entityGroups(): List<Pair<Int, List<String>>> =
    listOf(
        R.string.detail_actors to actorNames,
        R.string.detail_malware to malware,
        R.string.detail_tools to tools,
        R.string.detail_techniques to techniques,
        R.string.detail_cves to cves,
        R.string.detail_vendors to vendors,
        R.string.detail_products to products,
        R.string.detail_sectors to targetSectors,
        R.string.detail_countries to targetCountries,
    ).filter { it.second.isNotEmpty() }

/** The prose of a text section, or null when [section] is not one or the report left it out. */
internal fun Story.prose(section: StorySection): String? =
    when (section) {
        StorySection.AtAGlance -> atAGlance
        StorySection.Summary -> summary
        StorySection.HowItWorks -> howTheAttackWorks
        StorySection.AnalystObservation -> analystObservation
        StorySection.Indicators, StorySection.Entities, StorySection.Source -> null
    }?.takeIf { it.isNotBlank() }

/** The sections this story has something to show in. */
internal fun Story.sections(): List<StorySection> =
    StorySection.entries.filter { section ->
        when (section) {
            StorySection.Indicators -> indicators().isNotEmpty()
            StorySection.Entities -> entityGroups().isNotEmpty()
            StorySection.Source -> source.isNotBlank() || sourceUrl != null
            StorySection.AtAGlance, StorySection.Summary, StorySection.HowItWorks, StorySection.AnalystObservation -> prose(section) != null
        }
    }

/**
 * The section the reader is in, for the index bar. [tops] are the sections on screen with their top offsets, in
 * order; the current one is the last whose top has reached [line]. At the end of the list the last sections can
 * never get that high, so there the section the reader [jumped] to wins while it is on screen, else the last one.
 */
internal fun currentSection(
    tops: List<Pair<StorySection, Int>>,
    line: Int,
    atStart: Boolean,
    atEnd: Boolean,
    jumped: StorySection?,
): StorySection? {
    val reached = tops.lastOrNull { it.second <= line }?.first ?: tops.firstOrNull()?.first
    return when {
        !atEnd -> reached
        tops.any { it.first == jumped } -> jumped
        atStart -> reached
        else -> tops.lastOrNull()?.first
    }
}
