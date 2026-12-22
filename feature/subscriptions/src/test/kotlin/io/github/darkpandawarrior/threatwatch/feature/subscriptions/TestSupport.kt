package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import io.github.darkpandawarrior.threatwatch.core.uitest.ScreenHost
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse

val T0: Instant = Instant.parse("2026-12-22T09:00:00Z")

/** The demo server's section names, by the category key a filter holds. */
val SECTION_NAMES =
    mapOf(
        "general_threat_activity" to "General Threat Activity",
        "geopolitical_nation_state_watch" to "Geopolitical / Nation-State Watch",
        "incidents_and_breaches" to "Incidents and Breaches",
        "law_enforcement_takedowns" to "Law Enforcement & Takedowns",
        "notable_vulnerabilities" to "Notable Vulnerabilities",
        "ransomware_activity" to "Ransomware Activity",
        "third_party_supply_chain_risk" to "Third-Party / Supply Chain Risk",
    )

/**
 * The three subscriptions the demo server starts with, as of [T0]. They differ in filters, schedule and state, so
 * a picture of them shows whether rows can be told apart with their names covered.
 */
fun seededSubscriptions(): List<Subscription> {
    val kolkata = ZoneId.of("Asia/Kolkata")
    fun categories(vararg keys: String) = SubscriptionFilters().with(FilterField.Categories, keys.toList())
    return listOf(
        subscription("a", "Incident alert", filters = categories("incidents_and_breaches"), timezone = kolkata),
        subscription(
            "b",
            "All",
            filters = categories(*SECTION_NAMES.keys.toTypedArray()),
            cadence = Cadence.Hourly(0),
            timezone = kolkata,
            nextFireAt = T0.plusSeconds(30 * 60L),
        ),
        subscription(
            "c",
            "Healthcare ransomware",
            filters = categories("ransomware_activity", "incidents_and_breaches").with(FilterField.TargetSectors, listOf("Healthcare")),
            cadence = Cadence.Weekly(LocalTime.of(9, 0), DayOfWeek.MONDAY),
            timezone = kolkata,
            isPaused = true,
        ),
    )
}

/** Every character of [text] is laid out, at normal size and at twice the size. */
fun ComposeContentTestRule.assertNeverCut(
    host: ScreenHost,
    text: String,
) {
    Variant.entries.forEach { variant ->
        host.variant = variant
        waitForIdle()
        val results = mutableListOf<TextLayoutResult>()
        onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val laidOut = results.single()
        assertFalse((0 until laidOut.lineCount).any(laidOut::isLineEllipsized), "ellipsis in $variant")
        assertEquals(text.length, laidOut.getLineEnd(laidOut.lineCount - 1, visibleEnd = true), "cut in $variant")
    }
}

/** A ticker the test turns by hand: set [now] and every collector sees the new minute. */
class FakeMinuteTicker(start: Instant = T0) : MinuteTicker {
    val now = MutableStateFlow(start)

    override fun ticks(): Flow<Instant> = now
}

/**
 * Puts [viewModel] in a real `ViewModelStore` so a test can clear it the way the framework does when the screen is
 * gone (`onCleared` is protected, and calling it directly would not prove the framework path).
 */
class ClearableStore<T : ViewModel>(private val viewModel: T) {
    private val store = ViewModelStore()

    init {
        @Suppress("UNCHECKED_CAST")
        val factory = object : ViewModelProvider.Factory {
            override fun <V : ViewModel> create(modelClass: Class<V>): V = viewModel as V
        }
        ViewModelProvider(store, factory)[viewModel.javaClass]
    }

    fun clear() = store.clear()
}
