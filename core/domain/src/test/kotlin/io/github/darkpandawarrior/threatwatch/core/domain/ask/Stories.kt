package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.time.Instant

internal fun story(
    key: String,
    title: String = "Title $key",
    summary: String = "Summary",
    tlp: Tlp = Tlp.Green,
    actors: List<String> = emptyList(),
    sectors: List<String> = emptyList(),
    countries: List<String> = emptyList(),
    cves: List<String> = emptyList(),
    ransomware: Boolean = false,
) = Story(
    activityKey = key,
    title = title,
    summary = summary,
    source = "news_wire",
    sourceUrl = null,
    tlp = tlp,
    isRansomware = ransomware,
    actorNames = actors,
    sectionLabel = "General Threat Activity",
    malware = emptyList(),
    tools = emptyList(),
    techniques = emptyList(),
    cves = cves,
    vendors = emptyList(),
    products = emptyList(),
    targetSectors = sectors,
    targetCountries = countries,
    publishedAt = Instant.parse("2026-12-22T10:00:00Z"),
    analystObservation = null,
    atAGlance = "Glance",
    howTheAttackWorks = null,
    readTimeMinutes = 3,
)
