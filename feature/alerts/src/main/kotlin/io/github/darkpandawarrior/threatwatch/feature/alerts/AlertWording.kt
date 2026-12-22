package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.domain.insight.ReadingTime
import java.time.Duration

private const val MINUTES_PER_HOUR = 60

/** "3h 50m", "2h", "45m": how late a push went out. */
@Composable
internal fun sentDelay(delay: Duration): String {
    val hours = delay.toHours().toInt()
    val minutes = (delay.toMinutes() % MINUTES_PER_HOUR).toInt()
    return when {
        hours == 0 -> stringResource(R.string.alerts_delay_minutes, minutes)
        minutes == 0 -> stringResource(R.string.alerts_delay_hours, hours)
        else -> stringResource(R.string.alerts_delay_hours_minutes, hours, minutes)
    }
}

/** "9 min", "1 h", "11 h 40 min". */
@Composable
private fun readingDuration(total: Int): String {
    val hours = total / MINUTES_PER_HOUR
    val minutes = total % MINUTES_PER_HOUR
    return when {
        hours == 0 -> stringResource(R.string.alerts_reading_minutes, minutes)
        minutes == 0 -> stringResource(R.string.alerts_reading_hours, hours)
        else -> stringResource(R.string.alerts_reading_hours_minutes, hours, minutes)
    }
}

/** How long the stories take, saying so when it covers fewer than the alert holds. */
@Composable
internal fun readingSentence(reading: ReadingTime): String {
    val duration = readingDuration(reading.minutes)
    return when {
        reading.shown < reading.total && reading.timed < reading.shown ->
            pluralStringResource(R.plurals.alerts_reading_shown_some, reading.shown, duration, reading.timed, reading.shown)
        reading.shown < reading.total -> pluralStringResource(R.plurals.alerts_reading_shown, reading.shown, duration, reading.shown)
        reading.timed < reading.shown -> pluralStringResource(R.plurals.alerts_reading_some, reading.shown, duration, reading.timed, reading.shown)
        else -> pluralStringResource(R.plurals.alerts_reading_all, reading.shown, duration, reading.shown)
    }
}
