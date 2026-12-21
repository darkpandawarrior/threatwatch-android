package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.model.PushWindow
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowDto

// The news lane owns the feed's story mapping. These two are the minimum the matches endpoints need and
// are named apart on purpose so the orchestrator can fold them into the shared mapper at merge.

internal fun StoryCardDto.toMatchCard(): StoryCard =
    StoryCard(
        activityKey = activityKey,
        title = title,
        atAGlance = atAGlance.orEmpty(),
        publishedAt = parseInstant(publishedTs),
        sectionLabel = sectionLabel,
        readTimeMinutes = readTimeMinutes ?: 0,
    )

internal fun StoryDto.toMatchStory(): Story =
    Story(
        activityKey = activityKey,
        title = title,
        summary = summary.orEmpty(),
        source = source.orEmpty(),
        sourceUrl = sourceUrl,
        tlp = Tlp.parse(tlp),
        isRansomware = isRansomware,
        actorNames = actorNames,
        sectionLabel = sectionLabel,
        malware = malware,
        tools = tools,
        techniques = techniques,
        cves = cves,
        vendors = vendors,
        products = products,
        targetSectors = targetSectors,
        targetCountries = targetCountries,
        publishedAt = parseInstant(publishedTs),
        analystObservation = analystObservation,
        atAGlance = atAGlance.orEmpty(),
        howTheAttackWorks = howTheAttackWorks,
        readTimeMinutes = readTimeMinutes ?: 0,
    )

internal fun WindowDto.toModel(): PushWindow =
    PushWindow(
        id = id,
        start = parseInstant(windowStartAt),
        end = parseInstant(windowEndAt),
        matchedCount = matchedCount,
        sentAt = parseInstant(sentAt),
    )
