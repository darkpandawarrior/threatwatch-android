package io.github.darkpandawarrior.threatwatch.core.networkfake

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/** [count] more stories, every one older than the 30 days the seed covers, from the same templates. */
internal fun olderStories(
    now: Instant,
    count: Int,
): List<FakeStory> {
    val stories = ArrayList<FakeStory>(count)
    var round = 1
    while (stories.size < count) {
        // A seed of its own each round, so the keys, actors and places differ.
        val more = seedStories(now.minus(Duration.ofDays(31L * round)), seed = 20261221 + 1_000 + round)
        stories += more.take(count - stories.size)
        round++
    }
    return stories
}

private val ZONES = listOf("Asia/Kolkata", "Europe/London", "America/New_York", "Australia/Lord_Howe", "UTC")
private val TOPICS =
    listOf(
        "actors" to listOf("LockBit", "Akira", "Kimsuky", "APT41", "Salt Typhoon", "MuddyWater"),
        "target_sectors" to listOf("Healthcare", "Finance", "Energy", "Education"),
        "target_countries" to listOf("India", "United States", "Germany", "Japan"),
        "categories" to listOf("incidents_and_breaches", "ransomware_activity", "notable_vulnerabilities"),
    )

/** The [index]th extra subscription: every cadence, five time zones, one in four paused, the same on every run. */
internal fun generatedSubscription(
    index: Int,
    now: Instant,
): FakeSubscription {
    val (field, values) = TOPICS[index % TOPICS.size]
    val value = values[index % values.size]
    val time = LocalTime.of(index % 24, index * 7 % 60)
    val cadence =
        when (index % 6) {
            0 -> CadenceSpec("realtime")
            1 -> CadenceSpec("hourly", minute = index % 60)
            2 -> CadenceSpec("daily", time = time)
            3 -> CadenceSpec("weekly", time = time, dayOfWeek = index % DayOfWeek.entries.size)
            4 -> CadenceSpec("monthly", time = time, dayOfMonth = 1 + index % 28)
            else -> CadenceSpec("yearly", time = time, dayOfMonth = 1 + index % 28, month = 1 + index % 12)
        }
    val zone = ZONES[index % ZONES.size]
    val created = now.minusSeconds(60L * (index + 1)).truncatedTo(ChronoUnit.MILLIS)
    return FakeSubscription(
        id = UUID(0x5CA1_E000_0000_4000L, (0x8000_0000_0000_0000UL.toLong()) or index.toLong()).toString(),
        name = "${value.replaceFirstChar(Char::uppercase).replace('_', ' ')} watch ${index + 1}",
        filters = FILTER_FIELDS.associateWith { if (it == field) listOf(value) else emptyList() },
        cadence = cadence,
        timezone = zone,
        nextFireAt = nextFireAt(cadence, ZoneId.of(zone), now).truncatedTo(ChronoUnit.SECONDS),
        isPaused = index % 4 == 3,
        createdAt = created,
        updatedAt = created,
    )
}
