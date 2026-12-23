package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.LoadState
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HeroStatusTest {
    private val loading = LoadState.Loading
    private val done = LoadState.NotLoading(endOfPaginationReached = false)
    private val offline = LoadState.Error(DataException(DataError.Network.NoConnection))
    private val serverError = LoadState.Error(DataException(DataError.Network.Server(500)))
    private val at = Instant.parse("2026-12-22T08:30:00Z")

    private fun status(
        refresh: LoadState,
        hasItems: Boolean,
        offlineSince: Instant? = null,
        secondsSinceSuccess: Long? = 5,
    ) = heroStatus(refresh, hasItems, offlineSince, LiveState(lastSuccessAt = secondsSinceSuccess?.let(at::minusSeconds)), now = at)

    @Test
    fun `the word says how current the list is`() {
        assertEquals(HeroStatus.Loading, status(loading, hasItems = false))
        assertEquals(HeroStatus.Live, status(done, hasItems = true))
        assertEquals(HeroStatus.Live, status(done, hasItems = false))
        assertEquals(HeroStatus.Saved(at), status(done, hasItems = true, offlineSince = at))
        assertEquals(HeroStatus.Saved(at), status(offline, hasItems = true, offlineSince = at))
        assertEquals(HeroStatus.NotUpdated, status(offline, hasItems = true))
        assertEquals(HeroStatus.NotUpdated, status(serverError, hasItems = true))
        assertEquals(HeroStatus.NotConnected, status(offline, hasItems = false))
        assertEquals(HeroStatus.NotLoaded, status(serverError, hasItems = false))
    }

    @Test
    fun `it is live only while the last success is under two intervals old`() {
        assertEquals(HeroStatus.Loading, status(done, hasItems = true, secondsSinceSuccess = null), "nothing has answered yet")
        assertEquals(HeroStatus.Live, status(done, hasItems = true, secondsSinceSuccess = 119))
        assertEquals(HeroStatus.NotUpdated, status(done, hasItems = true, secondsSinceSuccess = 120))
        assertEquals(HeroStatus.NotUpdated, status(loading, hasItems = true, secondsSinceSuccess = 600))
        assertEquals(HeroStatus.Live, status(loading, hasItems = true, secondsSinceSuccess = 30))
    }

    @Test
    fun `an empty saved copy is never called live`() {
        assertEquals(HeroStatus.Saved(at), status(done, hasItems = false, offlineSince = at))
        assertEquals(HeroStatus.Loading, status(loading, hasItems = false, offlineSince = at))
        assertEquals(HeroStatus.NotConnected, status(offline, hasItems = false, offlineSince = at))
    }

    @Test
    fun `signed out is said whatever the list is doing`() {
        fun signedOut(
            refresh: LoadState,
            hasItems: Boolean,
        ) = heroStatus(refresh, hasItems, null, LiveState(signedOut = true), now = at)

        assertEquals(HeroStatus.SignedOut, signedOut(done, hasItems = false))
        assertEquals(HeroStatus.SignedOut, signedOut(loading, hasItems = false))
        assertEquals(HeroStatus.SignedOut, signedOut(serverError, hasItems = false))
        assertEquals(HeroStatus.SignedOut, signedOut(done, hasItems = true))
    }

    @Test
    fun `only a list on screen is counted`() {
        val counted = listOf(HeroStatus.Live, HeroStatus.Saved(at), HeroStatus.NotUpdated)
        val silent = listOf(HeroStatus.Loading, HeroStatus.NotConnected, HeroStatus.NotLoaded, HeroStatus.SignedOut)
        assertEquals(counted, (counted + silent).filter { it.showsCount })
    }

    @Test
    fun `a narrowed list is never called live and says when it was loaded`() {
        fun narrowed(
            refresh: LoadState,
            hasItems: Boolean = true,
            loadedAt: Instant? = at,
        ) = heroStatus(refresh, hasItems, null, LiveState(lastSuccessAt = at), now = at, narrowed = true, loadedAt = loadedAt)

        assertEquals(HeroStatus.Loaded(at), narrowed(done))
        assertEquals(HeroStatus.Loaded(at), narrowed(done, hasItems = false))
        assertEquals(HeroStatus.Loading, narrowed(done, loadedAt = null))
        assertEquals(HeroStatus.Loading, narrowed(loading, hasItems = false))
        assertEquals(HeroStatus.NotUpdated, narrowed(serverError))
        assertEquals(HeroStatus.NotConnected, narrowed(offline, hasItems = false))
        assertTrue(HeroStatus.Loaded(at).showsCount)
    }
}
