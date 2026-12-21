package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** One row of the timezone picker. [id] is what the API gets; [offset] is "UTC+05:30" at the time asked. */
data class ZoneOption(
    val id: String,
    val offset: String,
) {
    /** "Asia/Kolkata" reads better as "Asia / Kolkata"; the id stays untouched for sending. */
    val display: String get() = id.replace('_', ' ').replace("/", " / ")
}

/** The zones worth offering: `Region/City` ids from the real regions, plus UTC. No `Etc/`, no legacy aliases. */
object TimezoneCatalog {
    private val regions = setOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")

    fun all(
        now: Instant,
        ids: Set<String> = ZoneId.getAvailableZoneIds(),
    ): List<ZoneOption> =
        ids
            .filter { it == "UTC" || it.substringBefore('/') in regions && '/' in it }
            .sorted()
            .map { ZoneOption(it, offsetLabel(ZoneId.of(it), now)) }

    /** Substring match, any case, over the id (underscores as spaces) and the offset text. Blank query keeps all. */
    fun search(
        options: List<ZoneOption>,
        query: String,
    ): List<ZoneOption> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return options
        return options.filter { q in it.display.lowercase(Locale.ROOT) || q in it.id.lowercase(Locale.ROOT) || q in it.offset.lowercase(Locale.ROOT) }
    }

    fun offsetLabel(
        zone: ZoneId,
        now: Instant,
    ): String {
        val total = zone.rules.getOffset(now).totalSeconds
        if (total == 0) return "UTC"
        val sign = if (total < 0) '-' else '+'
        val abs = kotlin.math.abs(total)
        return "UTC%c%02d:%02d".format(Locale.ROOT, sign, abs / SECONDS_PER_HOUR, abs % SECONDS_PER_HOUR / SECONDS_PER_MINUTE)
    }

    private const val SECONDS_PER_HOUR = 3600
    private const val SECONDS_PER_MINUTE = 60
}
