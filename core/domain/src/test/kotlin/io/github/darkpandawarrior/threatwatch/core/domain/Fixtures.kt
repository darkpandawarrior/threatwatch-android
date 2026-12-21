package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import java.time.Instant
import java.time.ZoneId

val kolkata: ZoneId = ZoneId.of("Asia/Kolkata")
val london: ZoneId = ZoneId.of("Europe/London")

fun filtersOf(vararg pairs: Pair<FilterField, List<String>>) = SubscriptionFilters(mapOf(*pairs))

fun subscription(
    cadence: Cadence = Cadence.Hourly(0),
    filters: SubscriptionFilters = filtersOf(FilterField.Categories to listOf("incidents_and_breaches")),
    name: String = "Incident alert",
    timezone: ZoneId = kolkata,
    isPaused: Boolean = false,
) = Subscription(
    id = "sub-1",
    name = name,
    filters = filters,
    cadence = cadence,
    timezone = timezone,
    nextFireAt = null,
    isPaused = isPaused,
    createdAt = Instant.EPOCH,
    updatedAt = Instant.EPOCH,
)
