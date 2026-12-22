package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.LoadState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals

class HeroStatusTest {
    private val loading = LoadState.Loading
    private val done = LoadState.NotLoading(endOfPaginationReached = false)
    private val offline = LoadState.Error(DataException(DataError.Network.NoConnection))
    private val serverError = LoadState.Error(DataException(DataError.Network.Server(500)))
    private val at = Instant.parse("2026-12-22T08:30:00Z")

    @Test
    fun `the word says how current the list is`() {
        assertEquals(HeroStatus.Loading, heroStatus(loading, hasItems = false, offlineSince = null))
        assertEquals(HeroStatus.Live, heroStatus(done, hasItems = true, offlineSince = null))
        assertEquals(HeroStatus.Live, heroStatus(done, hasItems = false, offlineSince = null))
        assertEquals(HeroStatus.Saved(at), heroStatus(done, hasItems = true, offlineSince = at))
        assertEquals(HeroStatus.Saved(at), heroStatus(offline, hasItems = true, offlineSince = at))
        assertEquals(HeroStatus.NotUpdated, heroStatus(offline, hasItems = true, offlineSince = null))
        assertEquals(HeroStatus.NotUpdated, heroStatus(serverError, hasItems = true, offlineSince = null))
        assertEquals(HeroStatus.NotConnected, heroStatus(offline, hasItems = false, offlineSince = null))
        assertEquals(HeroStatus.NotLoaded, heroStatus(serverError, hasItems = false, offlineSince = null))
    }

    @Test
    fun `an empty saved copy is never called live`() {
        assertEquals(HeroStatus.Saved(at), heroStatus(done, hasItems = false, offlineSince = at))
        assertEquals(HeroStatus.Loading, heroStatus(loading, hasItems = false, offlineSince = at))
        assertEquals(HeroStatus.NotConnected, heroStatus(offline, hasItems = false, offlineSince = at))
    }

    @Test
    fun `a reload with stories on screen keeps the word it had`() {
        listOf(HeroStatus.NotUpdated, HeroStatus.Loading, HeroStatus.Live).forEach { before ->
            assertEquals(before, heroStatus(loading, hasItems = true, offlineSince = null, previous = before))
        }
        assertEquals(HeroStatus.Loading, heroStatus(loading, hasItems = false, offlineSince = null, previous = HeroStatus.Live))
    }

    @Test
    fun `only a list on screen is counted`() {
        val counted = listOf(HeroStatus.Live, HeroStatus.Saved(at), HeroStatus.NotUpdated)
        val silent = listOf(HeroStatus.Loading, HeroStatus.NotConnected, HeroStatus.NotLoaded)
        assertEquals(counted, (counted + silent).filter { it.showsCount })
    }
}
