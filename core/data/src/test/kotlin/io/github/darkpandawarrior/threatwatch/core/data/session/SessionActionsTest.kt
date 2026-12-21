package io.github.darkpandawarrior.threatwatch.core.data.session

import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrar
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceWorkScheduler
import io.github.darkpandawarrior.threatwatch.core.data.device.FixedTokenSource
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.data.device.InMemoryPushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionActionsTest {
    /** Records which session state was current when the revoke was scheduled. */
    private class StateCapturingScheduler(val stateNow: () -> SessionState) : DeviceWorkScheduler {
        var revokedWhile: SessionState? = null

        override fun enqueueRegister() = Unit

        override fun enqueueRevoke(deviceId: String) {
            revokedWhile = stateNow()
        }
    }

    @Test
    fun `sign-out revokes the device while still signed in, then signs out`() =
        runTest {
            val session = SessionManager(FixedTokenSource(), FlagStore(), appScope())
            session.signIn(AccessToken("a"))
            val scheduler = StateCapturingScheduler { session.state.value }
            val store = InMemoryPushTokenStore(PushTokenState("t", "t", "device-1"))
            val actions = SessionActions(DeviceRegistrar(store, scheduler), session)

            actions.signOut()
            advanceUntilIdle()

            assertTrue(scheduler.revokedWhile is SessionState.SignedIn, "revoke must run before the session ends")
            assertEquals(SessionState.SignedOut, session.state.value)
            assertEquals(null, store.current.deviceId, "registration is forgotten locally")
        }

    @Test
    fun `sign-out with no registered device still signs out`() =
        runTest {
            val session = SessionManager(FixedTokenSource(), FlagStore(), appScope())
            val actions = SessionActions(DeviceRegistrar(InMemoryPushTokenStore(), StateCapturingScheduler { session.state.value }), session)
            actions.signOut()
            assertEquals(SessionState.SignedOut, session.state.value)
            actions.signIn()
            assertTrue(session.state.value is SessionState.SignedIn)
        }
}
