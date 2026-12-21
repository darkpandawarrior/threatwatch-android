package io.github.darkpandawarrior.threatwatch.core.data.device

import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceRegistrarTest {
    private val store = InMemoryPushTokenStore()
    private val scheduler = RecordingScheduler()
    private val registrar = DeviceRegistrar(store, scheduler)

    @Test
    fun `a new token is persisted before the work is enqueued`() =
        runTest {
            registrar.onNewToken("t1")
            assertEquals("t1", store.current.latestToken)
            assertEquals(listOf("register"), scheduler.calls.toList())
        }

    @Test
    fun `sign-in enqueues only when a token is pending`() =
        runTest {
            registrar.onSignedIn()
            assertEquals(emptyList(), scheduler.calls.toList())
            store.setLatestToken("t1")
            registrar.onSignedIn()
            store.markRegistered("t1", "d1")
            registrar.onSignedIn()
            assertEquals(listOf("register"), scheduler.calls.toList())
        }

    @Test
    fun `revoke forgets locally, keeps the token pending and enqueues the delete`() =
        runTest {
            store.setLatestToken("t1")
            store.markRegistered("t1", "d1")
            registrar.revoke()
            assertEquals(PushTokenState("t1", null, null), store.current)
            assertEquals(listOf("revoke:d1"), scheduler.calls.toList())
        }

    @Test
    fun `revoke with no registered device does nothing`() =
        runTest {
            registrar.revoke()
            assertEquals(emptyList(), scheduler.calls.toList())
        }

    private fun TestScope.session(signedOut: Boolean) = SessionManager(FixedTokenSource(), FlagStore(signedOut), appScope())

    @Test
    fun `sign-in triggers the pending registration exactly once per transition`() =
        runTest {
            store.setLatestToken("t1")
            val session = session(signedOut = true)
            val observer = SessionObserver(session, registrar, appScope())
            observer.start()
            observer.start() // idempotent
            advanceUntilIdle()
            assertEquals(emptyList(), scheduler.calls.toList(), "signed out: nothing yet")

            session.signIn(AccessToken("a"))
            advanceUntilIdle()
            assertEquals(listOf("register"), scheduler.calls.toList())

            session.signIn(AccessToken("b")) // a token refresh is not a new sign-in
            advanceUntilIdle()
            assertEquals(listOf("register"), scheduler.calls.toList())

            session.signOut()
            advanceUntilIdle() // the observer must see the signed-out state, StateFlow conflates
            session.signIn(AccessToken("c"))
            advanceUntilIdle()
            assertEquals(listOf("register", "register"), scheduler.calls.toList())
        }

    @Test
    fun `sign-in with nothing pending enqueues nothing`() =
        runTest {
            val session = session(signedOut = true)
            SessionObserver(session, registrar, appScope()).start()
            advanceUntilIdle()
            session.signIn(AccessToken("a"))
            advanceUntilIdle()
            assertEquals(emptyList(), scheduler.calls.toList())
        }
}
