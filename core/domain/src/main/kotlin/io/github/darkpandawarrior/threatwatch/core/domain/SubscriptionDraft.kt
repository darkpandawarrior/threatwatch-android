package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId

/** Which cadence input an error refers to. */
enum class CadenceField { Minute, Time, DayOfWeek, DayOfMonth, Month }

sealed interface DraftError {
    data object NameBlank : DraftError

    data object NoFilter : DraftError

    data class MissingCadenceField(val field: CadenceField) : DraftError

    data class CadenceFieldOutOfRange(val field: CadenceField) : DraftError
}

/**
 * The editor's state. It is deliberately loose (every cadence input is nullable) so the user can
 * pass through half-filled states; [validate] says what is wrong and [toCadence] only yields a
 * value when the draft is complete.
 */
data class SubscriptionDraft(
    val name: String = "",
    val filters: SubscriptionFilters = SubscriptionFilters(),
    val cadenceKind: CadenceKind = CadenceKind.Realtime,
    val minute: Int? = null,
    val time: LocalTime? = null,
    val dayOfWeek: DayOfWeek? = null,
    val dayOfMonth: Int? = null,
    val month: Month? = null,
    val timezone: ZoneId = ZoneId.of("UTC"),
    /** Not sent on create (the API has no such field); used by [diff] for pause and resume. */
    val isPaused: Boolean = false,
) {
    /**
     * The cadence this draft describes, or null while it is incomplete or out of range.
     * The `!!`s are safe: [cadenceErrors] is empty only when each field its kind needs is set.
     */
    fun toCadence(): Cadence? =
        if (cadenceErrors().isNotEmpty()) {
            null
        } else {
            when (cadenceKind) {
                CadenceKind.Realtime -> Cadence.Realtime
                CadenceKind.Hourly -> Cadence.Hourly(minute!!)
                CadenceKind.Daily -> Cadence.Daily(time!!)
                CadenceKind.Weekly -> Cadence.Weekly(time!!, dayOfWeek!!)
                CadenceKind.Monthly -> Cadence.Monthly(time!!, dayOfMonth!!)
                CadenceKind.Yearly -> Cadence.Yearly(time!!, dayOfMonth!!, month!!)
            }
        }

    fun validate(): List<DraftError> =
        buildList {
            if (name.isBlank()) add(DraftError.NameBlank)
            if (filters.isEmpty) add(DraftError.NoFilter)
            addAll(cadenceErrors())
        }

    /**
     * Switches kind keeping only inputs the new kind also uses: the time carries across
     * daily/weekly/monthly/yearly, the day of month across monthly/yearly; the rest are dropped.
     */
    fun withKind(kind: CadenceKind): SubscriptionDraft =
        copy(
            cadenceKind = kind,
            minute = minute.takeIf { kind == CadenceKind.Hourly },
            time = time.takeIf { kind in TIME_KINDS },
            dayOfWeek = dayOfWeek.takeIf { kind == CadenceKind.Weekly },
            dayOfMonth = dayOfMonth.takeIf { kind == CadenceKind.Monthly || kind == CadenceKind.Yearly },
            month = month.takeIf { kind == CadenceKind.Yearly },
        )

    private fun cadenceErrors(): List<DraftError> =
        buildList {
            fun requireField(
                field: CadenceField,
                present: Boolean,
            ) {
                if (!present) add(DraftError.MissingCadenceField(field))
            }

            fun requireInRange(
                field: CadenceField,
                value: Int?,
                range: IntRange,
            ) {
                if (value == null) {
                    add(DraftError.MissingCadenceField(field))
                } else if (value !in range) {
                    add(DraftError.CadenceFieldOutOfRange(field))
                }
            }

            if (cadenceKind == CadenceKind.Hourly) {
                requireInRange(CadenceField.Minute, minute, Cadence.MINUTE_RANGE)
            }
            if (cadenceKind in TIME_KINDS) requireField(CadenceField.Time, time != null)
            if (cadenceKind == CadenceKind.Weekly) requireField(CadenceField.DayOfWeek, dayOfWeek != null)
            if (cadenceKind == CadenceKind.Monthly || cadenceKind == CadenceKind.Yearly) {
                requireInRange(CadenceField.DayOfMonth, dayOfMonth, Cadence.DAY_OF_MONTH_RANGE)
            }
            if (cadenceKind == CadenceKind.Yearly) requireField(CadenceField.Month, month != null)
        }

    companion object {
        private val TIME_KINDS =
            setOf(CadenceKind.Daily, CadenceKind.Weekly, CadenceKind.Monthly, CadenceKind.Yearly)

        /** Seeds the editor from an existing subscription. */
        fun from(subscription: Subscription): SubscriptionDraft {
            val base =
                SubscriptionDraft(
                    name = subscription.name,
                    filters = subscription.filters,
                    cadenceKind = subscription.cadence.kind,
                    timezone = subscription.timezone,
                    isPaused = subscription.isPaused,
                )
            return when (val c = subscription.cadence) {
                Cadence.Realtime -> base
                is Cadence.Hourly -> base.copy(minute = c.minute)
                is Cadence.Daily -> base.copy(time = c.time)
                is Cadence.Weekly -> base.copy(time = c.time, dayOfWeek = c.day)
                is Cadence.Monthly -> base.copy(time = c.time, dayOfMonth = c.dayOfMonth)
                is Cadence.Yearly -> base.copy(time = c.time, dayOfMonth = c.dayOfMonth, month = c.month)
            }
        }
    }
}
