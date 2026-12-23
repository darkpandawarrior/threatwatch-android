package io.github.darkpandawarrior.threatwatch.core.domain.map

import io.github.darkpandawarrior.threatwatch.core.model.Story
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * A window of stories played from its start to its end. A position is a share of the window: 0 is the start,
 * 1 the end, where every story shows.
 */
class Replay(
    stories: List<Story>,
    val from: Instant,
    val to: Instant,
) {
    /** Oldest first, each once. */
    val stories: List<Story> = stories.distinctBy { it.activityKey }.sortedBy { it.publishedAt }

    private val span = Duration.between(from, to).toMillis().coerceAtLeast(1)

    fun momentAt(position: Float): Instant = from.plusMillis((span * position.coerceIn(0f, 1f).toDouble()).toLong())

    /** The hour [position] has reached. A replay says this time, so it is where its stories are cut too. */
    fun hourAt(
        position: Float,
        zone: ZoneId,
    ): Instant = momentAt(position).atZone(zone).truncatedTo(ChronoUnit.HOURS).toInstant()

    /** How many of [stories], from the oldest, were out by [hourAt] of [position]. All of them at the end. */
    fun shownAt(
        position: Float,
        zone: ZoneId,
    ): Int {
        if (position >= 1f) return stories.size
        val moment = hourAt(position, zone)
        val found = stories.binarySearch { if (it.publishedAt <= moment) -1 else 1 }
        return -found - 1
    }

    /** Stories in each of [bins] equal slices of the window, oldest slice first. */
    fun histogram(bins: Int): List<List<Story>> {
        val slices = List(bins) { mutableListOf<Story>() }
        for (story in stories) {
            val share = Duration.between(from, story.publishedAt).toMillis().toDouble() / span
            slices[(share * bins).toInt().coerceIn(0, bins - 1)] += story
        }
        return slices
    }

    /** Changes each time [position] crosses into another day, or another hour in a window of a day or less. */
    fun stepAt(
        position: Float,
        zone: ZoneId,
    ): Long {
        val local = momentAt(position).atZone(zone)
        return if (byHour) local.truncatedTo(ChronoUnit.HOURS).toEpochSecond() else local.toLocalDate().toEpochDay()
    }

    /** Whether the window is short enough to count in hours. */
    val byHour: Boolean = Duration.between(from, to) <= Duration.ofHours(24)

    /** One step of [stepAt] as a share of the window, for playing without movement and for keys. */
    val stepSize: Float = (if (byHour) Duration.ofHours(1) else Duration.ofDays(1)).toMillis().toFloat() / span
}
