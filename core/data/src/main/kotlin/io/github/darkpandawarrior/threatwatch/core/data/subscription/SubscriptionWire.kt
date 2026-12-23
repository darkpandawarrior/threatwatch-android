package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.data.inReadingOrder
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.network.dto.CreateSubscriptionRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * A wire value that does not parse into a model type. It is a [SerializationException] so the network
 * layer's error mapping classes it as "the contract moved" (reported as a non-fatal) with no extra code.
 */
class WireFormatException(message: String, cause: Throwable? = null) : SerializationException(message, cause)

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

// Wire names of the six cadence keys; PATCH must send all six when the cadence is present.
private const val CADENCE = "cadence"
private const val MINUTE = "cadence_minute"
private const val TIME = "cadence_time"
private const val DAY_OF_WEEK = "cadence_day_of_week"
private const val DAY_OF_MONTH = "cadence_day_of_month"
private const val MONTH = "cadence_month"

/** Wire day of week is Monday = 0, [DayOfWeek.getValue] is Monday = 1. */
internal fun DayOfWeek.toWire(): Int = value - 1

internal fun dayOfWeekFromWire(wire: Int): DayOfWeek =
    if (wire in 0..6) DayOfWeek.of(wire + 1) else throw WireFormatException("cadence_day_of_week out of range: $wire")

internal fun parseInstant(raw: String): Instant =
    try {
        OffsetDateTime.parse(raw).toInstant()
    } catch (e: java.time.DateTimeException) {
        throw WireFormatException("bad timestamp: $raw", e)
    }

private fun parseTime(raw: String?): LocalTime =
    try {
        LocalTime.parse(requireNotNull(raw) { "missing" })
    } catch (e: Exception) {
        throw WireFormatException("bad cadence_time: $raw", e)
    }

private fun SubscriptionDto.toCadence(): Cadence =
    try {
        when (cadence.lowercase()) {
            "realtime" -> Cadence.Realtime
            "hourly" -> Cadence.Hourly(requireNotNull(cadenceMinute) { "cadence_minute" })
            "daily" -> Cadence.Daily(parseTime(cadenceTime))
            "weekly" -> Cadence.Weekly(parseTime(cadenceTime), dayOfWeekFromWire(requireNotNull(cadenceDayOfWeek) { "cadence_day_of_week" }))
            "monthly" -> Cadence.Monthly(parseTime(cadenceTime), requireNotNull(cadenceDayOfMonth) { "cadence_day_of_month" })
            "yearly" ->
                Cadence.Yearly(
                    parseTime(cadenceTime),
                    requireNotNull(cadenceDayOfMonth) { "cadence_day_of_month" },
                    Month.of(requireNotNull(cadenceMonth) { "cadence_month" }),
                )
            else -> throw WireFormatException("unknown cadence: $cadence")
        }
    } catch (e: WireFormatException) {
        throw e
    } catch (e: Exception) {
        // require() and the model's range checks throw IllegalArgumentException, Month.of a DateTimeException.
        throw WireFormatException("bad $cadence cadence: ${e.message}", e)
    }

internal fun SubscriptionDto.toModel(): Subscription =
    Subscription(
        id = id,
        name = name.inReadingOrder(),
        filters =
            SubscriptionFilters(
                mapOf(
                    FilterField.Categories to categories,
                    FilterField.Actors to actors,
                    FilterField.RansomwareFamilies to ransomwareFamilies,
                    FilterField.Products to products,
                    FilterField.Vendors to vendors,
                    FilterField.Tools to tools,
                    FilterField.Techniques to techniques,
                    FilterField.TargetSectors to targetSectors,
                    FilterField.TargetCountries to targetCountries,
                ).filterValues { it.isNotEmpty() }.mapValues { it.value.inReadingOrder() },
            ),
        cadence = toCadence(),
        timezone =
            try {
                ZoneId.of(timezone)
            } catch (e: java.time.DateTimeException) {
                throw WireFormatException("bad timezone: $timezone", e)
            },
        nextFireAt = nextFireAt?.let(::parseInstant),
        isPaused = isPaused,
        createdAt = parseInstant(createdAt),
        updatedAt = parseInstant(updatedAt),
    )

/** The cadence as the six wire keys; keys its kind does not use are null (the "must be unset" column). */
private class CadenceWire(
    val name: String,
    val minute: Int? = null,
    val time: LocalTime? = null,
    val dayOfWeek: Int? = null,
    val dayOfMonth: Int? = null,
    val month: Int? = null,
)

private fun Cadence.toWire(): CadenceWire =
    when (this) {
        Cadence.Realtime -> CadenceWire("realtime")
        is Cadence.Hourly -> CadenceWire("hourly", minute = minute)
        is Cadence.Daily -> CadenceWire("daily", time = time)
        is Cadence.Weekly -> CadenceWire("weekly", time = time, dayOfWeek = day.toWire())
        is Cadence.Monthly -> CadenceWire("monthly", time = time, dayOfMonth = dayOfMonth)
        is Cadence.Yearly -> CadenceWire("yearly", time = time, dayOfMonth = dayOfMonth, month = month.value)
    }

/** Null when the draft is incomplete: validate it first. Empty filter lists are omitted, a null cadence key is omitted. */
internal fun SubscriptionDraft.toCreateRequest(): CreateSubscriptionRequest? {
    val cadence = toCadence()?.toWire() ?: return null
    fun values(field: FilterField) = filters[field].takeIf { it.isNotEmpty() }
    return CreateSubscriptionRequest(
        name = name,
        categories = values(FilterField.Categories),
        actors = values(FilterField.Actors),
        ransomwareFamilies = values(FilterField.RansomwareFamilies),
        products = values(FilterField.Products),
        tools = values(FilterField.Tools),
        techniques = values(FilterField.Techniques),
        vendors = values(FilterField.Vendors),
        targetSectors = values(FilterField.TargetSectors),
        targetCountries = values(FilterField.TargetCountries),
        cadence = cadence.name,
        cadenceMinute = cadence.minute,
        cadenceTime = cadence.time?.format(TIME_FORMAT),
        cadenceDayOfWeek = cadence.dayOfWeek,
        cadenceDayOfMonth = cadence.dayOfMonth,
        cadenceMonth = cadence.month,
        timezone = timezone.id,
    )
}

/**
 * The PATCH body: only the keys that changed. A filter that changed is sent as an array, empty meaning
 * "clear". A changed cadence sends `cadence` plus all five other cadence keys with explicit nulls for
 * the unused ones (the API: "send cadence with all of its cadence fields", the others "must be unset").
 *
 * `is_paused` is never written here, even when [SubscriptionPatch.isPaused] is set: pause and resume go
 * through `PauseCoordinator` only (see [pauseBody]), so an editor save cannot overwrite a toggle.
 */
internal fun SubscriptionPatch.toJson(): JsonObject {
    val body = linkedMapOf<String, JsonElement>()
    name?.let { body["name"] = JsonPrimitive(it) }
    filters.forEach { (field, values) -> body[field.wireName] = JsonArray(values.map(::JsonPrimitive)) }
    cadence?.toWire()?.let { c ->
        body[CADENCE] = JsonPrimitive(c.name)
        body[MINUTE] = c.minute?.let(::JsonPrimitive) ?: JsonNull
        body[TIME] = c.time?.format(TIME_FORMAT)?.let(::JsonPrimitive) ?: JsonNull
        body[DAY_OF_WEEK] = c.dayOfWeek?.let(::JsonPrimitive) ?: JsonNull
        body[DAY_OF_MONTH] = c.dayOfMonth?.let(::JsonPrimitive) ?: JsonNull
        body[MONTH] = c.month?.let(::JsonPrimitive) ?: JsonNull
    }
    timezone?.let { body["timezone"] = JsonPrimitive(it.id) }
    return JsonObject(body)
}

/** The only PATCH body that carries `is_paused`. */
internal fun pauseBody(paused: Boolean): JsonObject = JsonObject(mapOf("is_paused" to JsonPrimitive(paused)))
