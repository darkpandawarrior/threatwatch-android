package io.github.darkpandawarrior.threatwatch.feature.insights

import io.github.darkpandawarrior.threatwatch.core.domain.insight.WindowSample
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import java.time.Instant
import java.time.ZoneId

val NOW: Instant = Instant.parse("2026-12-22T08:30:00Z")

/** A story naming only what it is given. */
fun named(
    key: String,
    actors: List<String> = emptyList(),
    malware: List<String> = emptyList(),
    cves: List<String> = emptyList(),
    techniques: List<String> = emptyList(),
    sectors: List<String> = emptyList(),
    countries: List<String> = emptyList(),
): Story =
    io.github.darkpandawarrior.threatwatch.core.testing
        .story(key)
        .copy(
            actorNames = actors,
            malware = malware,
            cves = cves,
            techniques = techniques,
            targetSectors = sectors,
            targetCountries = countries,
        )

fun sample(
    stories: List<Story>,
    serverCount: Int = stories.size,
) = WindowSample(stories, serverCount)

/** [count] stories that name nothing. */
fun quiet(
    prefix: String,
    count: Int,
): List<Story> = (0 until count).map { named("$prefix$it") }

fun subscription(
    id: String,
    name: String,
    field: FilterField,
    value: String,
    paused: Boolean = false,
) = Subscription(
    id = id,
    name = name,
    filters = SubscriptionFilters().with(field, listOf(value)),
    cadence = Cadence.Realtime,
    timezone = ZoneId.of("UTC"),
    nextFireAt = null,
    isPaused = paused,
    createdAt = NOW,
    updatedAt = NOW,
)
