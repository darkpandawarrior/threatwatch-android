package io.github.darkpandawarrior.threatwatch.core.data.session

import io.github.darkpandawarrior.threatwatch.core.data.device.FixedTokenSource
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.data.device.InMemoryPushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.NotificationDevice
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionActionsTest {
    private class Devices(val onRevoke: suspend () -> Outcome<Unit>) : DeviceRepository {
        override suspend fun register(token: String): Outcome<NotificationDevice> = error("not used")

        override suspend fun revoke() = onRevoke()
    }

    private val store = InMemoryPushTokenStore(PushTokenState("t", "t", "device-1"))

    private fun TestScope.session() = SessionManager(FixedTokenSource(), FlagStore(), appScope())

    @Test
    fun `the session outlives the whole revoke call, then ends`() =
        runTest {
            val session = session()
            session.signIn(AccessToken("a"))
            var tokenWhenServerAnswered: String? = null
            val devices =
                Devices {
                    delay(1_000)
                    tokenWhenServerAnswered = session.currentToken()
                    Outcome.Success(Unit)
                }
            SessionActions(devices, store, session).signOut()
            assertEquals("a", tokenWhenServerAnswered, "the DELETE needs the token until it completes")
            assertEquals(SessionState.SignedOut, session.state.value)
            assertEquals(PushTokenState("t", null, null), store.current, "the token stays pending for the next sign-in")
        }

    @Test
    fun `a revoke that fails or hangs does not block sign-out`() =
        runTest {
            for (devices in listOf(Devices { Outcome.Failure(DataError.NotFound) }, Devices { awaitCancellation() })) {
                val session = session()
                store.markRegistered("t", "device-1")
                val actions = SessionActions(devices, store, session)
                actions.signOut()
                assertEquals(SessionState.SignedOut, session.state.value)
                assertEquals(null, store.current.deviceId)
                actions.signIn()
                assertTrue(session.state.value is SessionState.SignedIn)
            }
        }
}
