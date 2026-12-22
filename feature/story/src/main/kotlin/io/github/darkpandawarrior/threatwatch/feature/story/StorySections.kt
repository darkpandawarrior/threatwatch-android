package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.annotation.StringRes
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.valuesOf
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters

/**
 * The foldable parts of a story, in reading order; the takeaway sits above them and is not one. One list drives
 * both the body and the index bar, so they cannot disagree. The names are what is saved for folded sections.
 */
internal enum class StorySection(
    @StringRes val title: Int,
) {
    Indicators(R.string.detail_indicators),
    Summary(R.string.detail_summary),
    HowItWorks(R.string.detail_how_it_works),
    AnalystObservation(R.string.detail_analyst_observation),
    Entities(R.string.detail_entities),
    Source(R.string.detail_source),
}

/** A name a story carries, and the kind of name it is. */
internal data class Indicator(
    val text: String,
    val kind: EntityField,
) {
    /** Ids, where one character matters. */
    val isIdentifier: Boolean get() = kind == EntityField.Cve || kind == EntityField.Technique

    /** The list of stories about this name. */
    fun filters(): FeedFilters =
        kind.filter?.let { FeedFilters(entities = SubscriptionFilters().with(it, listOf(text))) }
            ?: FeedFilters(cves = listOf(text))
}

private fun Story.named(field: EntityField): List<Indicator> = valuesOf(field).map { Indicator(it, field) }

private fun Story.grouped(vararg fields: Pair<Int, EntityField>): List<Pair<Int, List<Indicator>>> =
    fields.map { (label, field) -> label to named(field) }.filter { it.second.isNotEmpty() }

/** The things an analyst looks for first, each group with its label: actors, malware, CVEs, techniques. */
internal fun Story.profileGroups(): List<Pair<Int, List<Indicator>>> =
    grouped(
        R.string.detail_actors to EntityField.Actor,
        R.string.detail_malware to EntityField.Malware,
        R.string.detail_cves to EntityField.Cve,
        R.string.detail_techniques to EntityField.Technique,
    )

/** The same names in one list, in the same order. */
internal fun Story.indicators(): List<Indicator> = profileGroups().flatMap { it.second }

/** The other names, grouped. No name here is also in the threat profile. */
internal fun Story.entityGroups(): List<Pair<Int, List<Indicator>>> =
    grouped(
        R.string.detail_tools to EntityField.Tool,
        R.string.detail_vendors to EntityField.Vendor,
        R.string.detail_products to EntityField.Product,
        R.string.detail_sectors to EntityField.Sector,
        R.string.detail_countries to EntityField.Country,
    )

/** The prose of a text section, or null when [section] is not one or the report left it out. */
internal fun Story.prose(section: StorySection): String? =
    when (section) {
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
            StorySection.Summary, StorySection.HowItWorks, StorySection.AnalystObservation -> prose(section) != null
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
