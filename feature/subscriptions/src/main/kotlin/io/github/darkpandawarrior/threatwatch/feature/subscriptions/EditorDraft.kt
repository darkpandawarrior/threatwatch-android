package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WatchSeed
import io.github.darkpandawarrior.threatwatch.core.domain.insight.toFilters
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * What the editor keeps in the `SavedStateHandle` as one JSON string, so a draft survives process death. It is
 * plain strings and ints on purpose: no `java.time` types to serialize, and a value that no longer parses (an
 * unknown zone, a bad time) degrades to "unset" instead of crashing the restore.
 *
 * [filters] is keyed by the field's wire name, [labels] remembers what to SHOW for a value we SEND (key
 * `"<wireName>/<value>"`), so a chip still reads "Qilin Group" after the process is recreated.
 */
@Serializable
data class EditorDraft(
    val name: String = "",
    val filters: Map<String, List<String>> = emptyMap(),
    val labels: Map<String, String> = emptyMap(),
    val kind: String = CadenceKind.Daily.name,
    val minute: Int? = null,
    /** ISO local time, seconds kept when there are any: a saved time must come back as it was. */
    val time: String? = DEFAULT_TIME,
    /** `DayOfWeek.getValue()`: Monday = 1. */
    val dayOfWeek: Int? = null,
    val dayOfMonth: Int? = null,
    /** `Month.getValue()`: January = 1. */
    val month: Int? = null,
    val timezone: String = UTC,
) {
    fun selected(field: FilterField): List<String> = filters[field.wireName].orEmpty()

    /** What to show for [value] of [field]: the remembered label, or the value itself. */
    fun labelOf(
        field: FilterField,
        value: String,
    ): String = labels[labelKey(field, value)] ?: value

    fun toDomain(): SubscriptionDraft =
        SubscriptionDraft(
            name = name,
            filters =
                SubscriptionFilters(
                    FilterField.entries.mapNotNull { field -> selected(field).takeIf { it.isNotEmpty() }?.let { field to it } }.toMap(),
                ),
            cadenceKind = CadenceKind.entries.firstOrNull { it.name == kind } ?: CadenceKind.Realtime,
            minute = minute,
            time = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
            dayOfWeek = dayOfWeek?.let { runCatching { DayOfWeek.of(it) }.getOrNull() },
            dayOfMonth = dayOfMonth,
            month = month?.let { runCatching { Month.of(it) }.getOrNull() },
            timezone = runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.of(UTC)),
        )

    /** This draft with the editable fields of [domain] (labels are kept, those no longer selected are dropped). */
    fun withDomain(domain: SubscriptionDraft): EditorDraft {
        val newFilters = FilterField.entries.mapNotNull { f -> domain.filters[f].takeIf { it.isNotEmpty() }?.let { f.wireName to it } }.toMap()
        val kept =
            labels.filterKeys { key ->
                FilterField.entries.any { f -> newFilters[f.wireName].orEmpty().any { v -> labelKey(f, v) == key } }
            }
        return EditorDraft(
            name = domain.name,
            filters = newFilters,
            labels = kept,
            kind = domain.cadenceKind.name,
            minute = domain.minute,
            time = domain.time?.toString(),
            dayOfWeek = domain.dayOfWeek?.value,
            dayOfMonth = domain.dayOfMonth,
            month = domain.month?.value,
            timezone = domain.timezone.id,
        )
    }

    /**
     * This draft, opened as [opened], moved onto the newer server copy [fresh]: what the reader left alone takes
     * the newer value, so that saving sends only what the reader changed. The schedule's inputs move together,
     * each filter on its own.
     */
    fun rebasedOnto(
        opened: EditorDraft,
        fresh: EditorDraft,
    ): EditorDraft {
        val schedule = if (schedule() == opened.schedule()) fresh else this
        return copy(
            name = if (name == opened.name) fresh.name else name,
            filters =
                FilterField.entries
                    .mapNotNull { field ->
                        val untouched = selected(field).toSet() == opened.selected(field).toSet()
                        val values = if (untouched) fresh.selected(field) else selected(field)
                        values.takeIf { it.isNotEmpty() }?.let { field.wireName to it }
                    }.toMap(),
            kind = schedule.kind,
            minute = schedule.minute,
            time = schedule.time,
            dayOfWeek = schedule.dayOfWeek,
            dayOfMonth = schedule.dayOfMonth,
            month = schedule.month,
            timezone = if (timezone == opened.timezone) fresh.timezone else timezone,
        )
    }

    private fun schedule() = listOf(kind, minute, time, dayOfWeek, dayOfMonth, month)

    companion object {
        const val DEFAULT_TIME = "09:00"
        const val UTC = "UTC"
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun labelKey(
            field: FilterField,
            value: String,
        ) = "${field.wireName}/$value"

        /** A new subscription starts daily at 09:00 in the phone's zone. */
        fun seed(zone: ZoneId = ZoneId.systemDefault()) = EditorDraft(timezone = zone.id)

        /** A new subscription filled in from a list: its name and filters on top of [seed]. */
        fun from(
            watch: WatchSeed,
            zone: ZoneId = ZoneId.systemDefault(),
        ): EditorDraft {
            val filters = watch.toFilters()
            return seed(zone).copy(
                name = watch.name,
                filters = FilterField.entries.mapNotNull { f -> filters[f].takeIf { it.isNotEmpty() }?.let { f.wireName to it } }.toMap(),
                labels =
                    FilterField.entries
                        .flatMap { f -> filters[f].mapNotNull { value -> watch.labels[value]?.let { labelKey(f, value) to it } } }
                        .toMap(),
            )
        }

        /** Editing: everything the subscription has; values show as themselves until a lookup supplies a label. */
        fun from(subscription: Subscription): EditorDraft = EditorDraft().withDomain(SubscriptionDraft.from(subscription))
    }
}
