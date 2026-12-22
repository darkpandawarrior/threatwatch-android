package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.time.Instant

fun story(
    section: String = "Incidents and Breaches",
    actors: List<String> = emptyList(),
    malware: List<String> = emptyList(),
    cves: List<String> = emptyList(),
    techniques: List<String> = emptyList(),
    vendors: List<String> = emptyList(),
    products: List<String> = emptyList(),
    tools: List<String> = emptyList(),
    sectors: List<String> = emptyList(),
    countries: List<String> = emptyList(),
) = Story(
    activityKey = "k",
    title = "t",
    summary = "",
    source = "",
    sourceUrl = null,
    tlp = Tlp.Clear,
    isRansomware = false,
    actorNames = actors,
    sectionLabel = section,
    malware = malware,
    tools = tools,
    techniques = techniques,
    cves = cves,
    vendors = vendors,
    products = products,
    targetSectors = sectors,
    targetCountries = countries,
    publishedAt = Instant.parse("2026-12-22T00:00:00Z"),
    analystObservation = null,
    atAGlance = "",
    howTheAttackWorks = null,
    readTimeMinutes = 3,
)
