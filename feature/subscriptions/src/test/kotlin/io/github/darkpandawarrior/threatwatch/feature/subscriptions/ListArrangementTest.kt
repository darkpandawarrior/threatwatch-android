package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import kotlin.test.assertEquals

class ListArrangementTest {
    private val now = Instant.parse("2026-12-22T09:00:00Z")

    private fun at(hours: Long) = now.plus(Duration.ofHours(hours))

    private val daily = Cadence.Daily(LocalTime.of(9, 0))

    private val subs =
        listOf(
            subscription("soon", "beta", cadence = daily, nextFireAt = at(2)),
            subscription("later", "Alpha", cadence = daily, nextFireAt = at(48)),
            subscription("paused", "gamma", cadence = daily, isPaused = true, nextFireAt = at(1)),
            subscription("demand", "delta"),
            subscription("overdue", "Epsilon", cadence = daily, nextFireAt = at(-1)),
        )

    private fun ids(
        filter: SubscriptionFilter = SubscriptionFilter.All,
        order: SubscriptionOrder = SubscriptionOrder.Newest,
        pauses: Map<String, PauseUiState> = emptyMap(),
        held: Map<String, Boolean> = emptyMap(),
    ) = arrange(subs, ListControls(filter, order, held), pauses, now).map { it.id }

    private fun tapped(paused: Boolean) = PauseUiState(desired = paused, confirmed = !paused, syncing = true)

    @Test
    fun `each filter picks its rows and the counts agree`() {
        assertEquals(listOf("soon", "later", "paused", "demand", "overdue"), ids())
        assertEquals(listOf("soon", "later", "demand", "overdue"), ids(SubscriptionFilter.Active))
        assertEquals(listOf("paused"), ids(SubscriptionFilter.Paused))
        assertEquals(listOf("soon", "overdue"), ids(SubscriptionFilter.DueSoon))
        assertEquals(listOf(5, 4, 1, 2), SubscriptionFilter.entries.map { filterCounts(subs, emptyMap(), now)[it] })
    }

    @Test
    fun `the newest tap wins over the loaded row`() {
        val pauses = mapOf("soon" to tapped(true), "paused" to tapped(false))
        assertEquals(listOf("soon"), ids(SubscriptionFilter.Paused, pauses = pauses))
        assertEquals(listOf("paused", "overdue"), ids(SubscriptionFilter.DueSoon, pauses = pauses))
    }

    @Test
    fun `order by name ignores case and order by next fire puts on demand then paused last`() {
        assertEquals(listOf("later", "soon", "demand", "overdue", "paused"), ids(order = SubscriptionOrder.Name))
        assertEquals(listOf("overdue", "soon", "later", "demand", "paused"), ids(order = SubscriptionOrder.NextFire))
    }

    @Test
    fun `order by oldest sorts on the creation time`() {
        val made = listOf(subscription("new", "a").copy(createdAt = at(0)), subscription("old", "b").copy(createdAt = at(-48)))
        assertEquals(listOf("old", "new"), arrange(made, ListControls(order = SubscriptionOrder.Oldest), emptyMap(), now).map { it.id })
    }

    @Test
    fun `a held row stays listed and keeps its place while its switch moves`() {
        val pauses = mapOf("soon" to tapped(true))
        val held = mapOf("soon" to false)
        assertEquals(listOf("soon", "later", "demand", "overdue"), ids(SubscriptionFilter.Active, pauses = pauses, held = held))
        assertEquals(listOf("overdue", "soon", "later", "demand", "paused"), ids(order = SubscriptionOrder.NextFire, pauses = pauses, held = held))
        // The counts stay truthful about the switch even though the row has not left.
        assertEquals(3, filterCounts(subs, pauses, now)[SubscriptionFilter.Active])
    }

    @Test
    fun `a realtime row is never due soon, even with a time from the server`() {
        val realtime = listOf(subscription("live", "live", nextFireAt = at(-1)))
        assertEquals(emptyList(), arrange(realtime, ListControls(SubscriptionFilter.DueSoon), emptyMap(), now))
        assertEquals(0, filterCounts(realtime, emptyMap(), now)[SubscriptionFilter.DueSoon])
    }
}
