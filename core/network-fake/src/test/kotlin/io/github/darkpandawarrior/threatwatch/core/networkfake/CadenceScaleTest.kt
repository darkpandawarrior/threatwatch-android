package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.domain.NextFirePreview
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * The editor's preview of the next run against what the fake server answers when the same cadence is created,
 * in every time zone the JVM knows, on both sides of every clock change from 2026 to 2031, plus random
 * instants and random cadence fields.
 */
class CadenceScaleTest {
    private val from = Instant.parse("2026-01-01T00:00:00Z")
    private val to = Instant.parse("2031-01-01T00:00:00Z")

    private fun body(
        cadence: Cadence,
        zone: ZoneId,
    ): JsonObject =
        buildJsonObject {
            put("name", "n")
            putJsonArray("categories") { add("incidents_and_breaches") }
            put("timezone", zone.id)
            put("cadence", cadence.kind.name.lowercase())
            when (cadence) {
                Cadence.Realtime -> Unit
                is Cadence.Hourly -> put("cadence_minute", cadence.minute)
                is Cadence.Daily -> put("cadence_time", cadence.time.wire())
                is Cadence.Weekly -> {
                    put("cadence_time", cadence.time.wire())
                    put("cadence_day_of_week", cadence.day.value - 1)
                }
                is Cadence.Monthly -> {
                    put("cadence_time", cadence.time.wire())
                    put("cadence_day_of_month", cadence.dayOfMonth)
                }
                is Cadence.Yearly -> {
                    put("cadence_time", cadence.time.wire())
                    put("cadence_day_of_month", cadence.dayOfMonth)
                    put("cadence_month", cadence.month.value)
                }
            }
        }

    /** Every kind, aimed at the local date and time [around] when there is one. */
    private fun cadences(
        random: Random,
        zone: ZoneId,
        around: Instant,
    ): List<Cadence> {
        val local = around.atZone(zone)
        // A wall-clock time within two hours of the change, so gaps and repeated hours are hit.
        val time = local.toLocalTime().plusMinutes(random.nextLong(-120, 121)).withSecond(0).withNano(0)
        val day = local.dayOfMonth.coerceAtMost(28)
        return listOf(
            Cadence.Hourly(random.nextInt(60)),
            Cadence.Hourly(local.minute),
            Cadence.Daily(time),
            Cadence.Weekly(time, local.dayOfWeek),
            Cadence.Weekly(LocalTime.of(random.nextInt(24), random.nextInt(60)), DayOfWeek.of(random.nextInt(1, 8))),
            Cadence.Monthly(time, day),
            Cadence.Yearly(time, day, local.month),
            Cadence.Yearly(LocalTime.of(random.nextInt(24), random.nextInt(60)), random.nextInt(1, 29), Month.of(random.nextInt(1, 13))),
        )
    }

    @Test
    fun `the preview is the server's next run over five years in every zone`() {
        val seed = scaleSeed("cadence", 3003)
        val random = Random(seed)
        var cases = 0
        var zones = 0
        var changes = 0
        val wrong = mutableListOf<String>()
        val clock = MutableClock()
        val took =
            measureTime {
                var store = FakeStore(clock)
                ZoneId.getAvailableZoneIds().sorted().forEach { id ->
                    val zone = ZoneId.of(id)
                    zones++
                    // A store a zone, so it never holds more than one zone's subscriptions.
                    store = FakeStore(clock)
                    val transitions =
                        generateSequence(zone.rules.nextTransition(from)) { zone.rules.nextTransition(it.instant) }
                            .takeWhile { it.instant.isBefore(to) }
                            .map { it.instant }
                            .toList()
                    changes += transitions.size
                    val anywhere = List(4) { from.plusSeconds(random.nextLong(to.epochSecond - from.epochSecond)) }
                    (transitions + anywhere).forEach { at ->
                        cadences(random, zone, at).forEach { cadence ->
                            val before = at.minusSeconds(random.nextLong(0, 2 * 86_400))
                            val fire = NextFirePreview.next(cadence, zone, before)!!
                            listOf(before, at.minusSeconds(1), at, at.plusSeconds(random.nextLong(1, 7_200)), fire).forEach { now ->
                                clock.now = now
                                val server = Instant.parse(store.createSubscription(body(cadence, zone)).nextFireAt.toString())
                                val preview = NextFirePreview.next(cadence, zone, now)!!
                                cases++
                                if (server != preview && wrong.size < 20) {
                                    wrong += "$id $cadence now=$now (${now.atZone(zone)}) preview=$preview server=$server"
                                }
                                assertTrue(preview.isAfter(now), "seed $seed: $id $cadence at $now is not in the future: $preview")
                            }
                        }
                    }
                }
            }
        assertTrue(wrong.isEmpty(), "seed $seed, first differences:\n${wrong.joinToString("\n")}")
        scaleResult("cadence", "zones=$zones clockChanges=$changes cases=$cases differences=0 wall=$took")
    }
}
