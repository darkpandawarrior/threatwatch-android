package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import io.github.darkpandawarrior.threatwatch.core.network.dto.CreateSubscriptionRequest
import io.github.darkpandawarrior.threatwatch.core.network.dto.RegisterDeviceRequest
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCallEmpty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The app's real stack (Retrofit, BaseUrlInterceptor, AuthInterceptor, TokenAuthenticator, SessionManager)
 * against [FakeBackend] as base URL provider and token source: what the fake flavor runs.
 */
class FakeBackendStackTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clock = MutableClock()
    private val backend = FakeBackend(clock, refreshDelayMs = 50)
    private lateinit var session: SessionManager
    private lateinit var api: ThreatWatchApi

    @Before
    fun setUp() {
        val flag = object : SessionFlagStore {
            private val f = MutableStateFlow(false)
            override val signedOut: Flow<Boolean> = f
            override suspend fun setSignedOut(value: Boolean) { f.value = value }
        }
        backend.update { it.copy(latencyMs = 0) }
        session = SessionManager(backend, flag, scope)
        val client: OkHttpClient =
            NetworkFactory.okHttpClient(BaseUrlInterceptor(backend), AuthInterceptor(session), TokenAuthenticator(session), logToConsole = false)
                .newBuilder().readTimeout(3_000, TimeUnit.MILLISECONDS).build()
        api = NetworkFactory.api(client)
    }

    @After
    fun tearDown() {
        backend.shutdown()
        scope.cancel()
    }

    private fun mode(mode: FailureMode, scope: FailureScope = FailureScope.Once) =
        backend.update { it.copy(failureMode = mode, failureScope = scope) }

    @Test
    fun `first call has no token, gets 401, refreshes once and succeeds`() = runBlocking<Unit> {
        assertEquals(null, session.currentToken())
        val result = apiCall { api.getSections() }
        assertEquals(7, assertIs<NetworkResult.Success<*>>(result).let { (it.value as io.github.darkpandawarrior.threatwatch.core.network.dto.SectionsDto).items.size })
        assertNotNull(session.currentToken())
    }

    @Test
    fun `an expired token is refreshed and the call retried, invisibly`() = runBlocking<Unit> {
        api.getSections()
        val first = session.currentToken()
        backend.expireTokenNow()
        api.getSections()
        assertTrue(session.currentToken() != first)
    }

    @Test
    fun `forced 401 once recovers through the real refresh path`() = runBlocking<Unit> {
        api.getSections()
        mode(FailureMode.Unauthorized)
        val result = apiCall { api.getSections() }
        assertIs<NetworkResult.Success<*>>(result)
    }

    @Test
    fun `forced 401 always gives up after the single retry as Unauthorized`() = runBlocking<Unit> {
        api.getSections()
        mode(FailureMode.Unauthorized, FailureScope.Always)
        val failure = assertIs<NetworkResult.Failure>(apiCall { api.getSections() })
        assertEquals(NetworkError.Unauthorized, failure.error)
    }

    @Test
    fun `forced 500 and forced timeout map to Server and Timeout, then recover`() = runBlocking<Unit> {
        api.getSections()
        mode(FailureMode.ServerError)
        assertEquals(NetworkError.Server(500), assertIs<NetworkResult.Failure>(apiCall { api.getSections() }).error)
        mode(FailureMode.Timeout)
        assertEquals(NetworkError.Timeout, assertIs<NetworkResult.Failure>(apiCall { api.getSections() }).error)
        assertIs<NetworkResult.Success<*>>(apiCall { api.getSections() })
    }

    @Test
    fun `offline mode drops the connection, maps to NoConnection, Once then recovers`() = runBlocking<Unit> {
        api.getSections()
        mode(FailureMode.Offline)
        assertEquals(NetworkError.NoConnection, assertIs<NetworkResult.Failure>(apiCall { api.getSections() }).error)
        assertEquals(FailureMode.None, backend.config.value.failureMode, "one-shot is spent")
        assertIs<NetworkResult.Success<*>>(apiCall { api.getSections() })
    }

    @Test
    fun `offline Always keeps failing until cleared`() = runBlocking<Unit> {
        api.getSections()
        mode(FailureMode.Offline, FailureScope.Always)
        repeat(3) { assertEquals(NetworkError.NoConnection, assertIs<NetworkResult.Failure>(apiCall { api.getSections() }).error) }
        mode(FailureMode.None)
        assertIs<NetworkResult.Success<*>>(apiCall { api.getSections() })
    }

    @Test
    fun `every endpoint decodes into its DTO`() = runBlocking<Unit> {
        val sections = api.getSections()
        assertEquals(7, sections.items.size)
        assertTrue(api.getFilterOptions("target_countries", q = "In").items.isNotEmpty())
        val feed = api.getFeed(limit = 5, sectionKeys = listOf("ransomware_activity", "notable_vulnerabilities"))
        assertEquals(5, feed.items.size)
        assertEquals(false, feed.isExpand)
        assertEquals(5, api.getFeedExpanded(limit = 5, q = "a").items.size)
        val key = feed.items.first().activityKey
        assertEquals(key, api.getStory(key).activityKey)
        assertEquals(key, api.getStoryCard(key).activityKey)

        val device = api.registerDevice(RegisterDeviceRequest("android", "fcm-xyz", "Test Pixel"))
        assertEquals("revoked", api.revokeDevice(device.id).status)

        assertEquals(3, api.getSubscriptions().items.size)
        val created =
            api.createSubscription(
                CreateSubscriptionRequest(name = "n", targetCountries = listOf("India"), cadence = "daily", cadenceTime = "09:00:00", timezone = "Asia/Kolkata"),
            )
        assertEquals("daily", created.cadence)
        val patched = api.patchSubscription(created.id, buildJsonObject { put("is_paused", true) })
        assertTrue(patched.isPaused)
        assertTrue(api.getMatches(created.id).count >= 0)

        val sub = FakeSeed.SUBSCRIPTION_ID
        val matches = api.getMatches(sub, limit = 3)
        assertEquals(3, matches.items.size)
        assertEquals(matches.items[0].activityKey, api.getMatchedStory(sub, matches.items[0].activityKey).activityKey)
        val window = api.getWindowMatches(sub, FakeSeed.WINDOW_ID)
        assertEquals(3, window.window.matchedCount)
        assertEquals(3, window.items.size)

        assertEquals(NetworkResult.Success(Unit), apiCallEmpty { api.deleteSubscription(created.id) })
        val gone = assertIs<NetworkResult.Failure>(apiCallEmpty { api.deleteSubscription(created.id) })
        assertIs<NetworkError.Client>(gone.error)
        assertEquals(404, (gone.error as NetworkError.Client).code)
    }

    @Test
    fun `validation errors surface as Client with the field`() = runBlocking<Unit> {
        val failure = assertIs<NetworkResult.Failure>(apiCall { api.createSubscription(CreateSubscriptionRequest(name = "", cadence = "realtime")) })
        assertEquals(NetworkError.Client(422, "name is required", "name"), failure.error)
    }

    @Test
    fun `config defaults match the documented ones`() {
        assertEquals(BackendConfig(latencyMs = 300, tokenTtlSeconds = 120), FakeBackend(clock, 0).config.value)
    }
}
