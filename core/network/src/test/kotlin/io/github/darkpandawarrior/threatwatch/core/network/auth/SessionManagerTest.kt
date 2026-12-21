package io.github.darkpandawarrior.threatwatch.core.network.auth

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class SessionManagerTest {
    @Test
    fun `parallel refreshAfter calls with the same failed token share one slow refresh`() =
        runTest {
            val source = CountingTokenSource(delayMs = 1_000)
            val session = SessionManager(source, InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("old"))

            val results = (1..10).map { async { session.refreshAfter("old") } }.awaitAll()

            assertEquals(List(10) { "fresh" }, results)
            assertEquals(1, source.calls.get())
            assertEquals(1_000, currentTime, "ten waiters, one second: they did not queue ten refreshes")
            assertEquals("fresh", session.currentToken())
        }

    @Test
    fun `a caller whose failed token is already stale gets the current token without refreshing`() =
        runTest {
            val source = CountingTokenSource()
            val session = SessionManager(source, InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("current"))

            assertEquals("current", session.refreshAfter("older"))
            assertEquals("current", session.refreshAfter(null), "a request sent before any token existed")
            assertEquals(0, source.calls.get())
        }

    @Test
    fun `first refresh with no token yet fetches one`() =
        runTest {
            val source = CountingTokenSource()
            val session = SessionManager(source, InMemoryFlagStore(), backgroundScope)

            assertNull(session.currentToken())
            assertEquals("fresh", session.refreshAfter(null))
            assertEquals(1, source.calls.get())
        }

    @Test
    fun `refresh failure returns null, keeps the session, and the next 401 tries again`() =
        runTest {
            val source = CountingTokenSource(fail = true)
            val session = SessionManager(source, InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("old"))

            assertNull(session.refreshAfter("old"))
            assertNull(session.refreshAfter("old"))
            assertEquals(2, source.calls.get())
            assertEquals("old", session.currentToken())
        }

    @Test
    fun `sign out is persisted and restored, and a signed-out session refuses to refresh`() =
        runTest {
            val store = InMemoryFlagStore()
            val first = SessionManager(CountingTokenSource(), store, backgroundScope)
            first.signOut()
            assertIs<SessionState.SignedOut>(first.state.value)

            // "Process death": a new manager over the same store.
            val source = CountingTokenSource()
            val second = SessionManager(source, store, backgroundScope)
            runCurrent()
            assertIs<SessionState.SignedOut>(second.state.value)
            assertNull(second.refreshAfter(null))
            assertEquals(0, source.calls.get())

            second.signIn()
            assertIs<SessionState.SignedIn>(second.state.value)
        }
}
