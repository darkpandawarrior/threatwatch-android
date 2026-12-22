package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.domain.subscription
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverageTest {
    private val healthcare = SubscriptionFilters().with(FilterField.TargetSectors, listOf("Healthcare"))
    private val finance = story(sectors = listOf("Finance"))
    private val hospital = story(sectors = listOf("Healthcare"))
    private val active = subscription(filters = healthcare)
    private val paused = subscription(filters = healthcare, isPaused = true, name = "All")

    @Test
    fun `three stories of another sector are uncovered`() =
        assertEquals(Coverage.Uncovered, coverage(listOf(finance, finance, finance), listOf(active), emptyMap()))

    @Test
    fun `no subscription at all is uncovered`() = assertEquals(Coverage.Uncovered, coverage(listOf(finance), emptyList(), emptyMap()))

    @Test
    fun `one story fitting an active subscription is silent`() =
        assertEquals(Coverage.Silent, coverage(listOf(finance, hospital, finance), listOf(active), emptyMap()))

    @Test
    fun `one story fitting only a paused subscription names it`() =
        assertEquals(Coverage.PausedOnly(listOf(paused)), coverage(listOf(finance, hospital, finance), listOf(paused), emptyMap()))

    @Test
    fun `an active subscription that fits wins over a paused one`() =
        assertEquals(Coverage.Silent, coverage(listOf(hospital), listOf(paused, active), emptyMap()))

    @Test
    fun `categories that cannot be checked keep it silent`() {
        val byCategory = subscription(isPaused = true)
        assertEquals(Coverage.Silent, coverage(listOf(finance), listOf(byCategory), null))
    }

    @Test
    fun `fields are AND-ed, so the right actor in the wrong country is uncovered`() {
        val lockBitInIndia =
            SubscriptionFilters().with(FilterField.Actors, listOf("LockBit")).with(FilterField.TargetCountries, listOf("India"))
        val german = story(actors = listOf("LockBit"), countries = listOf("Germany"))
        assertEquals(Coverage.Uncovered, coverage(listOf(german, german), listOf(subscription(filters = lockBitInIndia)), emptyMap()))
    }

    private fun row(field: EntityField) = Standout(field, "x", Change.New, 2, 0, listOf(finance), emptyList())

    @Test
    fun `a CVE row is silent, and so is every row when the list is incomplete`() {
        assertEquals(Coverage.Silent, row(EntityField.Cve).coverage(emptyList(), emptyMap()))
        assertEquals(Coverage.Silent, row(EntityField.Actor).coverage(null, emptyMap()))
        assertEquals(Coverage.Uncovered, row(EntityField.Actor).coverage(emptyList(), emptyMap()))
    }
}
