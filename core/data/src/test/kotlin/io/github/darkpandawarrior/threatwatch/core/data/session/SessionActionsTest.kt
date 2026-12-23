package io.github.darkpandawarrior.threatwatch.core.data.session

import io.github.darkpandawarrior.threatwatch.core.data.NoOpErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.FakeThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrationRunner
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRun
import io.github.darkpandawarrior.threatwatch.core.data.device.FixedTokenSource
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.data.device.InMemoryPushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.device.RegistrationLock
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.testing.FakeAssistantAccess
import io.github.darkpandawarrior.threatwatch.core.testing.FakeVisitLog
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.data.subscription.RecordingSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.NotificationDevice
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import io.github.darkpandawarrior.threatwatch.core.network.dto.NotificationDeviceDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.RegisterDeviceRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.RevokeDeviceResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class SessionActionsTest {
    private class Devices(val onRevoke: suspend () -> Outcome<Unit>) : DeviceRepository {
        override suspend fun register(token: String): Outcome<NotificationDevice> = error("not used")

        override suspend fun revoke(endedSessionToken: String?) = onRevoke()
    }

    private class Alerts : AlertPoster {
        var cleared = 0

        override fun post(content: PushContent) = true

        override fun clear() {
            cleared++
        }
    }

    /** A server that answers a registration only when [registered] completes, and records revokes. */
    private class SlowServer : ThreatWatchApi by FakeThreatWatchApi() {
        val registered = CompletableDeferred<Unit>()
        val revoked = mutableListOf<String>()
        val revokedWith = mutableListOf<String?>()

        override suspend fun registerDevice(body: RegisterDeviceRequest): NotificationDeviceDto {
            registered.await()
            return NotificationDeviceDto("dev-9", "android", createdAt = "2026-10-23T12:25:58Z", updatedAt = "2026-10-23T12:25:58Z")
        }

        override suspend fun revokeDevice(
            deviceId: String,
            authorization: String?,
        ): RevokeDeviceResponse {
            revoked += deviceId
            revokedWith += authorization
            return RevokeDeviceResponse("revoked")
        }
    }

    private val store = InMemoryPushTokenStore(PushTokenState("t", "t", "device-1"))
    private val alerts = Alerts()
    private val lock = RegistrationLock()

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
            SessionActions(devices, store, session, alerts, lock, FakeNewsRepository(), SubscriptionCache(), {}, FakeVisitLog(), FakeAssistantAccess(), appScope()).signOut()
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
                val actions = SessionActions(devices, store, session, alerts, lock, FakeNewsRepository(), SubscriptionCache(), {}, FakeVisitLog(), FakeAssistantAccess(), appScope())
                actions.signOut()
                assertEquals(SessionState.SignedOut, session.state.value)
                assertEquals(null, store.current.deviceId)
                actions.signIn()
                assertTrue(session.state.value is SessionState.SignedIn)
            }
        }

    @Test
    fun `sign-out takes the alerts down even when the revoke fails or hangs`() =
        runTest {
            for (devices in listOf(Devices { Outcome.Failure(DataError.NotFound) }, Devices { awaitCancellation() })) {
                alerts.cleared = 0
                val session = session()
                SessionActions(devices, store, session, alerts, lock, FakeNewsRepository(), SubscriptionCache(), {}, FakeVisitLog(), FakeAssistantAccess(), appScope()).signOut()
                assertEquals(1, alerts.cleared)
            }
        }

    @Test
    fun `sign-out during a registration waits for it and revokes the new device`() =
        runTest {
            val server = SlowServer()
            val pending = InMemoryPushTokenStore(PushTokenState("t"))
            val session = session()
            val repository = DeviceRepositoryImpl(server, pending, { "Phone" }, RecordingSink())
            val runner = DeviceRegistrationRunner(session, pending, repository, lock, NoOpErrorReporter)
            val registering = launch { runner.register() }
            runCurrent()
            val signingOut = launch { SessionActions(repository, pending, session, alerts, lock, FakeNewsRepository(), SubscriptionCache(), {}, FakeVisitLog(), FakeAssistantAccess(), appScope()).signOut() }
            runCurrent()

            server.registered.complete(Unit)
            joinAll(registering, signingOut)

            assertEquals(listOf("dev-9"), server.revoked)
            assertEquals(PushTokenState("t", null, null), pending.current)
            assertEquals(SessionState.SignedOut, session.state.value)
        }

    @Test
    fun `a registration slower than sign-out does not leave the phone marked as registered`() =
        runTest {
            val server = SlowServer()
            val pending = InMemoryPushTokenStore(PushTokenState("t"))
            val session = session()
            session.signIn(AccessToken("a"))
            val repository = DeviceRepositoryImpl(server, pending, { "Phone" }, RecordingSink())
            val runner = DeviceRegistrationRunner(session, pending, repository, lock, NoOpErrorReporter)
            val registering = launch { runner.register() }
            runCurrent()

            SessionActions(repository, pending, session, alerts, lock, FakeNewsRepository(), SubscriptionCache(), {}, FakeVisitLog(), FakeAssistantAccess(), appScope()).signOut()
            assertEquals(SessionState.SignedOut, session.state.value, "a hung registration does not block sign-out")
            assertEquals(1, alerts.cleared)

            server.registered.complete(Unit)
            registering.join()
            runCurrent()
            assertEquals(listOf("dev-9"), server.revoked, "the server must not keep a phone that signed out")
            assertEquals(listOf<String?>("Bearer a"), server.revokedWith, "with the token of the session that registered it")
            assertEquals(PushTokenState("t", null, null), pending.current)
            assertEquals(DeviceRun.SkippedSignedOut, runner.register(), "and the lock is free again")
        }

    @Test
    fun `a registration that lands while the session is ending is still revoked`() =
        runTest {
            val server = SlowServer()
            val pending = InMemoryPushTokenStore(PushTokenState("t"))
            var landing: suspend () -> Unit = {}
            val flags =
                object : SessionFlagStore by FlagStore() {
                    override suspend fun setSignedOut(value: Boolean) {
                        if (value) landing()
                    }
                }
            val session = SessionManager(FixedTokenSource(), flags, appScope())
            session.signIn(AccessToken("a"))
            val repository = DeviceRepositoryImpl(server, pending, { "Phone" }, RecordingSink())
            val runner = DeviceRegistrationRunner(session, pending, repository, lock, NoOpErrorReporter)
            val registering = launch { runner.register() }
            runCurrent()
            // Past the wait for the lock, and in before the stored registration is cleared.
            landing = {
                server.registered.complete(Unit)
                registering.join()
            }

            SessionActions(repository, pending, session, alerts, lock, FakeNewsRepository(), SubscriptionCache(), {}, FakeVisitLog(), FakeAssistantAccess(), appScope()).signOut()
            runCurrent()

            assertEquals(listOf("dev-9"), server.revoked, "the server must not keep a phone that signed out")
            assertEquals(listOf<String?>("Bearer a"), server.revokedWith)
            assertEquals(PushTokenState("t", null, null), pending.current)
        }
}
