package io.github.darkpandawarrior.threatwatch.feature.debug

import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.RegistrationLock
import io.github.darkpandawarrior.threatwatch.core.data.install.InstallIdSource
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.data.session.SessionActions
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.testing.FakeAssistantAccess
import io.github.darkpandawarrior.threatwatch.core.testing.FakeVisitLog
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.SeededPush
import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenSource
import io.github.darkpandawarrior.threatwatch.core.security.DefaultSecurityPolicy
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DebugViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private class FakeControls(override val seededPush: SeededPush?) : BackendControls {
        private val _config = MutableStateFlow(BackendConfig())
        override val isFake = seededPush != null
        override val config: StateFlow<BackendConfig> = _config.asStateFlow()
        var expired = 0

        override fun update(transform: (BackendConfig) -> BackendConfig) = _config.update(transform)

        override fun expireTokenNow() {
            expired++
        }

        var published = 0

        override fun publishNow() {
            published++
        }
    }

    private class MemoryStore : PushTokenStore {
        private val flow = MutableStateFlow(PushTokenState("tok", "tok", "dev-1"))
        override val state: Flow<PushTokenState> = flow

        override suspend fun setLatestToken(token: String) = Unit

        override suspend fun markRegistered(token: String, deviceId: String) = Unit

        override suspend fun clearRegistration() {
            flow.value = flow.value.copy(registeredToken = null, deviceId = null)
        }
    }

    private class Poster(var accept: Boolean = true) : AlertPoster {
        val posted = mutableListOf<PushContent>()
        var delivered = 0

        override fun deliver(content: PushContent): Boolean {
            delivered++
            return post(content)
        }

        override fun post(content: PushContent): Boolean {
            posted += content
            return accept
        }
    }

    private class Live : LiveCheck {
        override val state = MutableStateFlow(LiveState())
        var asked = 0

        override suspend fun showNew() = Unit

        override fun checkNow() {
            asked++
        }
    }

    private val live = Live()

    private class Reporter : ErrorReporter {
        val nonFatals = mutableListOf<Throwable>()
        val logs = mutableListOf<String>()

        override fun recordNonFatal(throwable: Throwable, keys: Map<String, String>) {
            nonFatals += throwable
        }

        override fun log(message: String) {
            logs += message
        }
    }

    private val seed = SeededPush("8127922c-a1f5-47c1-ac3e-9886058a9dce", "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10", "Ransomware", "Three new", 3)
    private val poster = Poster()
    private val reporter = Reporter()
    private val policy = DefaultSecurityPolicy()
    private var revokes = 0

    private fun viewModel(controls: FakeControls = FakeControls(seed), scope: kotlinx.coroutines.CoroutineScope): DebugViewModel {
        val session = SessionManager(object : TokenSource { override suspend fun refresh() = AccessToken("x") }, object : SessionFlagStore {
            private val f = MutableStateFlow(false)
            override val signedOut: Flow<Boolean> = f
            override suspend fun setSignedOut(value: Boolean) { f.value = value }
        }, scope)
        val devices = object : DeviceRepository {
            override suspend fun register(token: String) = error("not used")
            override suspend fun revoke(endedSessionToken: String?): Outcome<Unit> { revokes++; return Outcome.Success(Unit) }
        }
        val store = MemoryStore()
        return DebugViewModel(
            controls, session, SessionActions(devices, store, session, poster, RegistrationLock(), FakeNewsRepository(), SubscriptionCache(), {}, FakeVisitLog(), FakeAssistantAccess(), CoroutineScope(Dispatchers.Unconfined)), store, poster, reporter,
            InstallIdSource { "install-1" }, policy, policy, RequestLog(), live,
        )
    }

    @Test
    fun `latency, failure mode and scope write straight into the backend config`() =
        runTest {
            val controls = FakeControls(seed)
            val vm = viewModel(controls, backgroundScope)
            vm.setLatency(1_200)
            vm.setFailureMode(FailureMode.ServerError)
            vm.setFailureScope(FailureScope.Always)
            assertEquals(BackendConfig(latencyMs = 1_200, failureMode = FailureMode.ServerError, failureScope = FailureScope.Always), controls.config.value)
            vm.setLatency(999_999)
            assertEquals(10_000, controls.config.value.latencyMs)
            vm.expireTokenNow()
            assertEquals(1, controls.expired)
        }

    @Test
    fun `publish a story makes the server publish and the live check run at once`() =
        runTest {
            val controls = FakeControls(seed)
            val vm = viewModel(controls, backgroundScope)
            vm.publishStory()
            assertEquals(1, controls.published)
            assertEquals(1, live.asked)
            assertEquals(DebugNotice.StoryPublished, vm.notice.value)
        }

    @Test
    fun `fire seeded push posts the same content a data message would`() =
        runTest {
            val vm = viewModel(scope = backgroundScope)
            vm.fireSeededPush()
            advanceUntilIdle()
            assertEquals(
                PushContent(AlertTarget(seed.subscriptionId, seed.windowId), "Ransomware", "Three new", 3),
                poster.posted.single(),
            )
            assertEquals(DebugNotice.PushPosted, vm.notice.value)
            poster.accept = false
            vm.fireSeededPush()
            advanceUntilIdle()
            assertEquals(DebugNotice.PushNotShown, vm.notice.value)
        }

    @Test
    fun `on the live backend there is no seeded push and nothing is posted`() =
        runTest {
            val vm = viewModel(FakeControls(null), backgroundScope)
            assertFalse(vm.state.value.canFireSeededPush)
            vm.fireSeededPush()
            assertTrue(poster.posted.isEmpty())
            assertNull(vm.notice.value)
        }

    @Test
    fun `sign out revokes the registered device and the state follows`() =
        runTest {
            val vm = viewModel(scope = backgroundScope)
            vm.signOut()
            advanceUntilIdle()
            assertEquals(1, revokes)
            assertEquals(DebugNotice.SignedOut, vm.notice.value)
            vm.noticeShown()
            assertNull(vm.notice.value)
        }

    @Test
    fun `signing in asks for the feed at once, as sign-out emptied the saved copy`() =
        runTest {
            val vm = viewModel(scope = backgroundScope)
            vm.signIn()
            advanceUntilIdle()
            assertEquals(1, live.asked)
        }

    @Test
    fun `test non-fatal and force crash`() =
        runTest {
            val vm = viewModel(scope = backgroundScope)
            vm.recordTestNonFatal()
            assertIs<DebugTestException>(reporter.nonFatals.single())
            assertEquals(1, reporter.logs.size)
            assertFailsWith<DebugCrashException> { vm.crashNow() }
        }

    @Test
    fun `screen protection toggle reaches the policy`() =
        runTest {
            val vm = viewModel(scope = backgroundScope)
            vm.setScreenProtection(false)
            assertFalse(policy.screenProtectionEnabled.value)
        }

    @Test
    fun `each preset sets latency, mode and scope together`() =
        runTest {
            val controls = FakeControls(seed)
            val vm = viewModel(controls, backgroundScope)
            vm.applyPreset(ScenarioPreset.Offline)
            assertEquals(BackendConfig(failureMode = FailureMode.Offline, failureScope = FailureScope.Always), controls.config.value)
            vm.applyPreset(ScenarioPreset.Slow)
            assertEquals(BackendConfig(latencyMs = 3_000), controls.config.value)
            vm.applyPreset(ScenarioPreset.ServerErrors)
            assertEquals(BackendConfig(failureMode = FailureMode.ServerError, failureScope = FailureScope.Always), controls.config.value)
            assertTrue(ScenarioPreset.ServerErrors.isActive(controls.config.value))
            assertEquals(0, controls.expired)
            vm.applyPreset(ScenarioPreset.ExpiredToken)
            assertEquals(BackendConfig(), controls.config.value)
            assertEquals(1, controls.expired)
            assertFalse(ScenarioPreset.ExpiredToken.isActive(controls.config.value))
        }

    @Test
    fun `the expired window push goes through deliver with an id the server never issued`() =
        runTest {
            val vm = viewModel(scope = backgroundScope)
            vm.fireExpiredWindowPush()
            advanceUntilIdle()
            val content = poster.posted.single()
            assertEquals(1, poster.delivered)
            assertEquals(AlertTarget(seed.subscriptionId, "00000000-0000-4000-8000-000000000000"), content.target)
            assertNull(content.title)
            assertNull(content.body)
        }

    @Test
    fun `the composer sends only when both ids are valid`() =
        runTest {
            val vm = viewModel(scope = backgroundScope)
            val good = PushDraft(seed.subscriptionId, " ${seed.windowId.uppercase()} ", "Title", "", "7")
            assertTrue(good.isSendable)
            for (bad in listOf("", "1-1-1-1-1", "../../etc", seed.windowId + "0")) {
                assertFalse(good.copy(windowId = bad).isSendable, bad)
                assertFalse(good.copy(subscriptionId = bad).isSendable, bad)
                vm.sendPush(good.copy(windowId = bad))
            }
            advanceUntilIdle()
            assertTrue(poster.posted.isEmpty())
            vm.sendPush(good)
            advanceUntilIdle()
            assertEquals(PushContent(AlertTarget(seed.subscriptionId, seed.windowId), "Title", null, 7), poster.posted.single())
            assertEquals(1, poster.delivered)
        }
}
