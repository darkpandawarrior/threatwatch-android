package io.github.darkpandawarrior.threatwatch.core.security.export

import io.github.darkpandawarrior.threatwatch.core.model.ExportSummary
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing
import java.time.Instant

/** The stories that may be written, and the count of what may not. */
data class ExportSelection(
    val stories: List<Story>,
    val summary: ExportSummary,
)

/**
 * Applies the rule Share applies ([tlpSharing]) to a list: a blocked story is never written. A `null` in [read]
 * is a story that could not be read, so its marking is unknown and it stays out. [total] is how many stories the
 * server says the list has.
 */
fun selectForExport(
    read: List<Story?>,
    total: Int,
): ExportSelection {
    // A story without a readable date is a broken one: a report must not carry a date the server did not give.
    val known = read.filterNotNull().filter { it.publishedAt != Instant.EPOCH }
    val (blocked, allowed) = known.partition { tlpSharing(it.tlp) == TlpSharing.Blocked }
    val red = blocked.count { it.tlp == Tlp.Red }
    return ExportSelection(
        allowed,
        ExportSummary(
            included = allowed.size,
            amber = allowed.count { it.tlp == Tlp.Amber },
            amberStrict = allowed.count { it.tlp == Tlp.AmberStrict },
            red = red,
            unmarked = blocked.size - red,
            unread = read.size - known.size,
            loaded = read.size,
            total = maxOf(total, read.size),
        ),
    )
}
