package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.Story

/** One window's stories as loaded, and how many the server says the window holds. */
data class WindowSample(
    val stories: List<Story>,
    val serverCount: Int,
)

enum class Change { New, Up }

/**
 * A name that is new or more frequent in the current window. [stories] are the current ones carrying it, newest
 * first. [alsoNamed] lists the other names carried by exactly the same stories, which share this row.
 */
data class Standout(
    val field: EntityField,
    val name: String,
    val change: Change,
    val now: Int,
    val before: Int,
    val stories: List<Story>,
    val alsoNamed: List<Pair<EntityField, String>>,
)

sealed interface Comparison {
    data class Compared(val rows: List<Standout>) : Comparison

    data object NothingBefore : Comparison

    data class TooFewBefore(val stories: Int) : Comparison

    data class TooMany(val count: Int) : Comparison

    /** A window's stories do not add up to the server's count: the list moved while it was being read. */
    data object Changed : Comparison
}

/** The most stories a window may hold for two windows to be compared. */
const val COMPARE_CAP = 200

/** Fewer earlier stories than this say nothing about what is usual. */
private const val MIN_BEFORE = 5
private const val MIN_NEW = 2
private const val MIN_UP = 3

/**
 * Compares the names in [current] with those in [previous]. A story in both windows counts as current only, but
 * each window is checked for completeness before that removal.
 */
fun compareWindows(
    current: WindowSample,
    previous: WindowSample,
): Comparison {
    val now = current.stories.newestFirst()
    val earlier = previous.stories.newestFirst()
    if (current.serverCount > COMPARE_CAP) return Comparison.TooMany(current.serverCount)
    if (previous.serverCount > COMPARE_CAP) return Comparison.TooMany(previous.serverCount)
    if (now.size != current.serverCount || earlier.size != previous.serverCount) return Comparison.Changed
    val nowKeys = now.mapTo(HashSet()) { it.activityKey }
    val before = earlier.filterNot { it.activityKey in nowKeys }
    if (before.isEmpty()) return Comparison.NothingBefore
    if (before.size < MIN_BEFORE) return Comparison.TooFewBefore(before.size)

    val candidates =
        EntityField.entries.flatMap { field ->
            val earlierByName = before.byName(field)
            now
                .byName(field)
                .mapNotNull { (key, named) ->
                    val count = named.stories.size
                    val countBefore = earlierByName[key]?.stories?.size ?: 0
                    change(count, countBefore, now.size, before.size)?.let {
                        Standout(field, named.name, it, count, countBefore, named.stories, emptyList())
                    }
                }.sortedBy { it.name.lowercase() }
        }
    val rows =
        candidates
            // Story lists are cut from one sorted list, so equal sets of stories give equal key lists.
            .groupBy { row -> row.stories.map { it.activityKey } }
            .values
            .map { same -> same.first().copy(alsoNamed = same.drop(1).map { it.field to it.name }) }
            .sortedWith(
                compareByDescending<Standout> { it.now }
                    .thenByDescending { it.now - it.before }
                    .thenByDescending { it.stories.first().publishedAt }
                    .thenBy { it.name.lowercase() },
            )
    return Comparison.Compared(rows)
}

/** [nowTotal] and [beforeTotal] are the windows' sizes: without them a busy week would lift every name. */
private fun change(
    now: Int,
    before: Int,
    nowTotal: Int,
    beforeTotal: Int,
): Change? =
    when {
        before == 0 -> Change.New.takeIf { now >= MIN_NEW }
        now >= MIN_UP && now >= 2 * before && now * beforeTotal > before * nowTotal -> Change.Up
        else -> null
    }

/** Each story once, newest first. */
internal fun List<Story>.newestFirst(): List<Story> = distinctBy { it.activityKey }.sortedByDescending { it.publishedAt }

internal class Named(
    val name: String,
    val stories: List<Story>,
)

/**
 * The stories carrying each name of one kind, by [valueKey]. The name shown is the most frequent spelling and,
 * on a tie, the one in the newest story. Expects a list from [newestFirst].
 */
internal fun List<Story>.byName(field: EntityField): Map<String, Named> =
    flatMap { story -> story.valuesOf(field).map { it to story } }
        .groupBy { (spelling, _) -> checkNotNull(valueKey(spelling)) }
        .mapValues { (_, hits) ->
            // groupingBy keeps first-seen order, so maxBy settles a tie on the newest story's spelling.
            val spelling = hits.groupingBy { it.first }.eachCount().maxBy { it.value }.key
            Named(spelling, hits.map { it.second })
        }

data class ValueCount(
    val name: String,
    val stories: Int,
)

/** The names of one kind, most stories first, then the most recently reported. */
fun topValues(
    stories: List<Story>,
    field: EntityField,
): List<ValueCount> =
    stories
        .newestFirst()
        .byName(field)
        .values
        .sortedWith(
            compareByDescending<Named> { it.stories.size }
                .thenByDescending { it.stories.first().publishedAt }
                .thenBy { it.name.lowercase() },
        ).map { ValueCount(it.name, it.stories.size) }
