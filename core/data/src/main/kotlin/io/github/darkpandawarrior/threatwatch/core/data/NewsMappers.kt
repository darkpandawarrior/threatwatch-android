package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.database.StoryCardEntity
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.dto.FilterOptionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * Parses the API's ISO-8601 timestamps, with or without an offset (`Z`, `+05:30`). A bad value becomes the
 * epoch instead of failing the whole page: one malformed row must not blank the feed.
 */
internal fun parseInstant(raw: String): Instant =
    try {
        OffsetDateTime.parse(raw).toInstant()
    } catch (_: DateTimeParseException) {
        try {
            Instant.parse(raw)
        } catch (_: DateTimeParseException) {
            Instant.EPOCH
        }
    }

internal fun SectionDto.toModel() = Section(key = key, label = label.inReadingOrder())

internal fun FilterOptionDto.toModel() = FilterOption(value = value, label = label.inReadingOrder())

internal fun StoryDto.toCardDto() =
    StoryCardDto(
        activityKey = activityKey,
        title = title,
        atAGlance = atAGlance,
        publishedTs = publishedTs,
        sectionLabel = sectionLabel,
        readTimeMinutes = readTimeMinutes,
    )

internal fun <T> PageDto<*>.withItems(items: List<T>) =
    PageDto(count, page, size, totalPages, limit, offset, hasNext, hasPrevious, isExpand, items)

internal fun StoryCardDto.toModel() =
    StoryCard(
        activityKey = activityKey,
        title = title.inReadingOrder(),
        atAGlance = atAGlance.orEmpty().inReadingOrder(),
        publishedAt = parseInstant(publishedTs),
        sectionLabel = sectionLabel.inReadingOrder(),
        readTimeMinutes = readTimeMinutes ?: 0,
    )

internal fun StoryCardDto.toEntity(
    position: Int,
    cachedAt: Long,
) = StoryCardEntity(
    activityKey = activityKey,
    title = title.inReadingOrder(),
    atAGlance = atAGlance.orEmpty().inReadingOrder(),
    publishedAt = parseInstant(publishedTs).toEpochMilli(),
    sectionLabel = sectionLabel.inReadingOrder(),
    readTimeMinutes = readTimeMinutes ?: 0,
    position = position,
    cachedAt = cachedAt,
)

internal fun StoryCardEntity.toModel() =
    StoryCard(
        activityKey = activityKey,
        title = title,
        atAGlance = atAGlance,
        publishedAt = Instant.ofEpochMilli(publishedAt),
        sectionLabel = sectionLabel,
        readTimeMinutes = readTimeMinutes,
    )

fun StoryDto.toModel() =
    Story(
        activityKey = activityKey,
        title = title.inReadingOrder(),
        summary = summary.orEmpty().inReadingOrder(),
        source = source.orEmpty().inReadingOrder(),
        sourceUrl = sourceUrl?.takeIf { it.isNotBlank() },
        tlp = Tlp.parse(tlp),
        isRansomware = isRansomware,
        actorNames = actorNames.inReadingOrder(),
        sectionLabel = sectionLabel.inReadingOrder(),
        malware = malware.inReadingOrder(),
        tools = tools.inReadingOrder(),
        techniques = techniques.inReadingOrder(),
        cves = cves.inReadingOrder(),
        vendors = vendors.inReadingOrder(),
        products = products.inReadingOrder(),
        targetSectors = targetSectors.inReadingOrder(),
        targetCountries = targetCountries.inReadingOrder(),
        publishedAt = parseInstant(publishedTs),
        analystObservation = analystObservation?.inReadingOrder()?.takeIf { it.isNotBlank() },
        atAGlance = atAGlance.orEmpty().inReadingOrder(),
        howTheAttackWorks = howTheAttackWorks?.inReadingOrder()?.takeIf { it.isNotBlank() },
        readTimeMinutes = readTimeMinutes ?: 0,
    )

/**
 * 404 is "not found". 408 and 429 say "not now", so they are faults of the moment like a 5xx. Other 4xx are the
 * server rejecting the request (with the field when it names one).
 */
internal fun NetworkError.toDataError(): DataError =
    when (this) {
        NetworkError.Unauthorized -> DataError.Network.Unauthorized
        NetworkError.Timeout -> DataError.Network.Timeout
        NetworkError.NoConnection -> DataError.Network.NoConnection
        is NetworkError.Server -> DataError.Network.Server(code)
        is NetworkError.Client ->
            when (code) {
                HTTP_NOT_FOUND -> DataError.NotFound
                HTTP_REQUEST_TIMEOUT, HTTP_TOO_MANY_REQUESTS -> DataError.Network.Server(code)
                else -> DataError.Validation(field, message?.inReadingOrder() ?: "HTTP $code")
            }
        is NetworkError.Serialization -> DataError.Network.Unknown
        is NetworkError.Unknown -> DataError.Network.Unknown
    }

/** Server faults and contract drift are worth a non-fatal; the user being offline or unauthorised is not. */
internal fun NetworkError.isReportable(): Boolean = this is NetworkError.Server || this is NetworkError.Serialization

private const val HTTP_NOT_FOUND = 404
private const val HTTP_REQUEST_TIMEOUT = 408
private const val HTTP_TOO_MANY_REQUESTS = 429
