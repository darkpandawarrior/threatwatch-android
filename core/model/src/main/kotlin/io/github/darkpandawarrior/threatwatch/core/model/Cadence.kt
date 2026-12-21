package io.github.darkpandawarrior.threatwatch.core.model

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month

enum class CadenceKind { Realtime, Hourly, Daily, Weekly, Monthly, Yearly }

/**
 * When a subscription fires. Each variant carries exactly the fields its kind needs, so a weekly
 * cadence without a day, or an hourly one with a time, cannot be constructed. Ranges are enforced
 * in `init` and mirror the server: minute 0-59, day of month 1-28.
 *
 * Times are local to the subscription's timezone. Mapping to the wire format lives in the network
 * layer (note the wire's `cadence_day_of_week` has Monday = 0, unlike [DayOfWeek.getValue]).
 */
sealed interface Cadence {
    val kind: CadenceKind

    data object Realtime : Cadence {
        override val kind get() = CadenceKind.Realtime
    }

    data class Hourly(val minute: Int) : Cadence {
        init {
            require(minute in MINUTE_RANGE) { "minute must be in $MINUTE_RANGE, was $minute" }
        }

        override val kind get() = CadenceKind.Hourly
    }

    data class Daily(val time: LocalTime) : Cadence {
        override val kind get() = CadenceKind.Daily
    }

    data class Weekly(val time: LocalTime, val day: DayOfWeek) : Cadence {
        override val kind get() = CadenceKind.Weekly
    }

    data class Monthly(val time: LocalTime, val dayOfMonth: Int) : Cadence {
        init {
            require(dayOfMonth in DAY_OF_MONTH_RANGE) { "dayOfMonth must be in $DAY_OF_MONTH_RANGE, was $dayOfMonth" }
        }

        override val kind get() = CadenceKind.Monthly
    }

    data class Yearly(val time: LocalTime, val dayOfMonth: Int, val month: Month) : Cadence {
        init {
            require(dayOfMonth in DAY_OF_MONTH_RANGE) { "dayOfMonth must be in $DAY_OF_MONTH_RANGE, was $dayOfMonth" }
        }

        override val kind get() = CadenceKind.Yearly
    }

    companion object {
        val MINUTE_RANGE = 0..59

        /** 28, not 31: the server avoids months that lack the day. */
        val DAY_OF_MONTH_RANGE = 1..28
    }
}
