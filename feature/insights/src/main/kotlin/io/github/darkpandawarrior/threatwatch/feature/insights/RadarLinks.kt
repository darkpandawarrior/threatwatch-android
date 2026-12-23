package io.github.darkpandawarrior.threatwatch.feature.insights

import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.toWatch
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import java.time.Instant

/** The feed filters for one name. Only a CVE has no subscription field and goes in its own slot. */
private fun valueFilters(
    field: EntityField,
    name: String,
): FeedFilters =
    field.filter?.let { FeedFilters(entities = SubscriptionFilters().with(it, listOf(name))) }
        ?: FeedFilters(cves = listOf(name))

/** The stories behind a row: the name, published in the window the row was counted in. */
internal fun storiesAbout(
    field: EntityField,
    name: String,
    from: Instant,
    to: Instant,
): FeedFilters = valueFilters(field, name).copy(published = PublishedRange.Between(from, to))

/** A new subscription for one name, whenever its stories are published. */
internal fun watchFor(
    field: EntityField,
    name: String,
): Watch = FeedQuery(filters = valueFilters(field, name)).toWatch(emptyMap())

/** The feed filters for one country, under every spelling its stories used. */
private fun countryFilters(spellings: List<String>): FeedFilters =
    FeedFilters(entities = SubscriptionFilters().with(FilterField.TargetCountries, spellings))

/** The stories behind a country on the map. */
internal fun storiesTargeting(
    spellings: List<String>,
    from: Instant,
    to: Instant,
): FeedFilters = countryFilters(spellings).copy(published = PublishedRange.Between(from, to))

/** A new subscription for one country. */
internal fun watchTargeting(spellings: List<String>): Watch = FeedQuery(filters = countryFilters(spellings)).toWatch(emptyMap())
