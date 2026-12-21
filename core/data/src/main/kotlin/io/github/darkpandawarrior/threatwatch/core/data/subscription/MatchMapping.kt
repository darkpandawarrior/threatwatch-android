package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.data.toModel
import io.github.darkpandawarrior.threatwatch.core.model.PushWindow
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowDto

// Story mapping is the news side's (`NewsMappers.kt`); the matches endpoints return the same DTOs.
internal fun StoryCardDto.toMatchCard(): StoryCard = toModel()

internal fun StoryDto.toMatchStory(): Story = toModel()

internal fun WindowDto.toModel(): PushWindow =
    PushWindow(
        id = id,
        start = parseInstant(windowStartAt),
        end = parseInstant(windowEndAt),
        matchedCount = matchedCount,
        sentAt = parseInstant(sentAt),
    )
