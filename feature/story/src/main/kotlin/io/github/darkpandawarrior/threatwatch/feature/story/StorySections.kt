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

/** The names read first, one labelled row for each kind the story has. */
internal fun Story.nameRows(): List<Pair<Int, List<Indicator>>> =
    grouped(
        R.string.detail_row_actor to EntityField.Actor,
        R.string.detail_row_malware to EntityField.Malware,
        R.string.detail_row_exploits to EntityField.Cve,
        R.string.detail_row_technique to EntityField.Technique,
        R.string.detail_row_sector to EntityField.Sector,
        R.string.detail_row_country to EntityField.Country,
    )

/** The other names, grouped. No name here is also in [nameRows]. */
internal fun Story.entityGroups(): List<Pair<Int, List<Indicator>>> =
    grouped(
        R.string.detail_tools to EntityField.Tool,
        R.string.detail_vendors to EntityField.Vendor,
        R.string.detail_products to EntityField.Product,
    )

/** The prose of a text section, or null when [section] is not one or the report left it out. */
internal fun Story.prose(section: StorySection): String? =
    when (section) {
        StorySection.Summary -> summary
        StorySection.HowItWorks -> howTheAttackWorks
        StorySection.AnalystObservation -> analystObservation
        StorySection.Entities, StorySection.Source -> null
    }?.takeIf { it.isNotBlank() }

/** The sections this story has something to show in. */
internal fun Story.sections(): List<StorySection> =
    StorySection.entries.filter { section ->
        when (section) {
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
