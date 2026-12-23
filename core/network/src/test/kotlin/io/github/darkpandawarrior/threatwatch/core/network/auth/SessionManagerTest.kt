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
    fun `one refresh answers everyone queued behind it, though the token text did not change`() =
        runTest {
            // The live flavor's source hands back the token it was built with.
            val source = CountingTokenSource(delayMs = 1_000, issue = { "same" })
            val session = SessionManager(source, InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("same"))

            val results = (1..10).map { async { session.refreshAfter("same") } }.awaitAll()

            assertEquals(List(10) { "same" }, results)
            assertEquals(1, source.calls.get())
            assertEquals(1_000, currentTime, "the waiters did not queue ten refreshes")

            assertEquals("same", session.refreshAfter("same"), "a 401 that arrives later tries again")
            assertEquals(2, source.calls.get())
        }

    @Test
    fun `parallel callers share one failed refresh, and a later 401 tries again`() =
        runTest {
            val source = CountingTokenSource(delayMs = 1_000, fail = true)
            val session = SessionManager(source, InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("old"))

            val results = (1..10).map { async { session.refreshAfter("old") } }.awaitAll()

            assertEquals(List(10) { null }, results)
            assertEquals(1, source.calls.get())
            assertEquals(1_000, currentTime, "the waiters did not queue ten refreshes")

            assertNull(session.refreshAfter("old"))
            assertEquals(2, source.calls.get())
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

    @Test
    fun `refreshing is true while the refresh runs and false after a success`() =
        runTest {
            val session = SessionManager(CountingTokenSource(delayMs = 500), InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("old"))
            assertEquals(false, session.refreshing.value)

            val call = async { session.refreshAfter("old") }
            runCurrent()
            assertEquals(true, session.refreshing.value, "mid-flight")
            call.await()
            assertEquals(false, session.refreshing.value)
        }

    @Test
    fun `refreshing is cleared when the refresh fails`() =
        runTest {
            val session = SessionManager(CountingTokenSource(fail = true, delayMs = 500), InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("old"))

            val call = async { session.refreshAfter("old") }
            runCurrent()
            assertEquals(true, session.refreshing.value)
            assertNull(call.await())
            assertEquals(false, session.refreshing.value)
        }

    @Test
    fun `refreshing is cleared when the caller is cancelled mid refresh`() =
        runTest {
            val session = SessionManager(CountingTokenSource(delayMs = 5_000), InMemoryFlagStore(), backgroundScope)
            session.signIn(AccessToken("old"))

            val call = async { session.refreshAfter("old") }
            runCurrent()
            assertEquals(true, session.refreshing.value)
            call.cancel()
            runCurrent()
            assertEquals(false, session.refreshing.value)
        }
}
