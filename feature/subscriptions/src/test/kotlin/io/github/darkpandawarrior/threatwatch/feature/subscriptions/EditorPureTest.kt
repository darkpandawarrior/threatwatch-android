package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.CadenceField
import io.github.darkpandawarrior.threatwatch.core.domain.DraftError
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EditorPureTest {
    private val categories = SubscriptionFilters().with(FilterField.Categories, listOf("ransomware"))

    @Test
    fun `a draft survives JSON and maps to the same domain draft`() {
        val domain =
            SubscriptionDraft(
                name = "Watch",
                filters = categories.with(FilterField.Actors, listOf("qilin")),
                cadenceKind = CadenceKind.Yearly,
                time = LocalTime.of(7, 5),
                dayOfMonth = 14,
                month = Month.MARCH,
                timezone = ZoneId.of("Europe/Berlin"),
            )
        val draft = EditorDraft().withDomain(domain)
        val json = Json.encodeToString(draft)
        assertEquals(domain, Json.decodeFromString<EditorDraft>(json).toDomain())
    }

    @Test
    fun `values that no longer parse become unset instead of crashing the restore`() {
        val bad = EditorDraft(kind = "Fortnightly", time = "25:99", dayOfWeek = 9, month = 13, timezone = "Mars/Olympus")
        val domain = bad.toDomain()
        assertEquals(CadenceKind.Realtime, domain.cadenceKind)
        assertEquals(null, domain.time)
        assertEquals(null, domain.dayOfWeek)
        assertEquals(null, domain.month)
        assertEquals(ZoneId.of("UTC"), domain.timezone)
    }

    @Test
    fun `the summary describes a complete cadence and estimates the next run`() {
        val draft = SubscriptionDraft(name = "x", filters = categories, cadenceKind = CadenceKind.Daily, time = LocalTime.of(10, 0), timezone = ZoneId.of("UTC"))
        val summary = editorSummary(draft, now = T0) // 09:00 UTC
        assertEquals(EditorSummary.Ready("Daily, 10:00, UTC", "in 1h"), summary)
    }

    @Test
    fun `a realtime summary has no countdown and no zone`() {
        val draft = SubscriptionDraft(name = "x", filters = categories, cadenceKind = CadenceKind.Realtime, timezone = ZoneId.of("Asia/Kolkata"))
        assertEquals(EditorSummary.AsPublished, editorSummary(draft, now = T0))
    }

    @Test
    fun `an incomplete cadence says what is missing instead of a wrong sentence`() {
        val draft = SubscriptionDraft(name = "x", filters = categories, cadenceKind = CadenceKind.Weekly, time = LocalTime.of(10, 0))
        val summary = editorSummary(draft, now = T0)
        assertEquals(EditorSummary.Incomplete(listOf(DraftError.MissingCadenceField(CadenceField.DayOfWeek))), summary)
    }

    @Test
    fun `the timezone list holds region cities and UTC only, searchable by name or offset`() {
        val ids = setOf("Asia/Kolkata", "Europe/Berlin", "America/Argentina/Buenos_Aires", "UTC", "Etc/GMT+5", "US/Eastern", "SystemV/AST4", "EST", "Zulu")
        val all = TimezoneCatalog.all(T0, ids)
        assertEquals(listOf("America/Argentina/Buenos_Aires", "Asia/Kolkata", "Europe/Berlin", "UTC"), all.map { it.id })
        assertEquals("UTC+05:30", all.first { it.id == "Asia/Kolkata" }.offset)
        assertEquals("UTC-03:00", all.first { it.id == "America/Argentina/Buenos_Aires" }.offset)
        assertEquals("UTC", all.first { it.id == "UTC" }.offset)
        assertEquals(listOf("Asia/Kolkata"), TimezoneCatalog.search(all, "kolk").map { it.id })
        assertEquals(listOf("Asia/Kolkata"), TimezoneCatalog.search(all, "+05:30").map { it.id })
        assertEquals(listOf("America/Argentina/Buenos_Aires"), TimezoneCatalog.search(all, "buenos aires").map { it.id })
        assertEquals(all, TimezoneCatalog.search(all, "  "))
        assertTrue(TimezoneCatalog.search(all, "zzz").isEmpty())
    }
}
