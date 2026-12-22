package io.github.darkpandawarrior.threatwatch.core.network

import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.CountingTokenSource
import io.github.darkpandawarrior.threatwatch.core.network.auth.InMemoryFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCallEmpty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The Retrofit interface through the real client stack against a plain MockWebServer: URLs, headers, bodies. */
class ThreatWatchApiWireTest {
    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var api: ThreatWatchApi

    @Before
    fun setUp() {
        server.start()
        val base = server.url("/api/v1/")
        val provider = object : BaseUrlProvider { override suspend fun baseUrl(): HttpUrl = base }
        val session = SessionManager(CountingTokenSource(), InMemoryFlagStore(), scope)
        runBlocking { session.signIn(AccessToken("t0k3n")) }
        api =
            NetworkFactory.api(
                NetworkFactory.okHttpClient(
                    BaseUrlInterceptor(provider),
                    AuthInterceptor(session),
                    TokenAuthenticator(session),
                    logToConsole = false,
                ),
            )
    }

    @After
    fun tearDown() {
        server.close()
        scope.cancel()
    }

    private fun json(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    private val emptyPage =
        """{"count":0,"page":1,"size":20,"total_pages":0,"limit":20,"offset":0,"has_next":false,"has_previous":false,"items":[]}"""

    @Test
    fun `base url, bearer header, repeated filters and the fixed is_expand flag reach the server`() =
        runBlocking<Unit> {
            json(emptyPage)
            api.getFeed(limit = 20, offset = 40, sectionKeys = listOf("a", "b"), isRansomware = true, q = "fort inet")

            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("Bearer t0k3n", request.headers["Authorization"])
            val url = request.url
            assertEquals(listOf("api", "v1", "cyber-news"), url.pathSegments)
            assertEquals(listOf("a", "b"), url.queryParameterValues("section_key"))
            assertEquals("false", url.queryParameter("is_expand"))
            assertEquals("40", url.queryParameter("offset"))
            assertEquals("true", url.queryParameter("is_ransomware"))
            assertEquals("fort inet", url.queryParameter("q"))
            assertEquals(null, url.queryParameter("tlp"), "unset filters are not sent")
        }

    @Test
    fun `an activity key with a colon survives the path`() =
        runBlocking<Unit> {
            json("""{"activity_key":"source_campaign_shadow:srcdoc_x","title":"T","section_label":"S","published_ts":"2026-10-23T13:32:00Z"}""")
            val story = api.getStory("source_campaign_shadow:srcdoc_x")

            assertEquals("source_campaign_shadow:srcdoc_x", story.activityKey)
            val url = server.takeRequest().url
            assertEquals("source_campaign_shadow:srcdoc_x", url.pathSegments.last())
            assertEquals("true", url.queryParameter("is_expand"))
        }

    @Test
    fun `patch sends exactly the keys given, including an empty list`() =
        runBlocking<Unit> {
            json(
                """{"id":"s","name":"n","cadence":"realtime","timezone":"UTC","is_paused":true,"created_at":"2026-10-23T12:00:00Z","updated_at":"2026-10-23T12:00:00Z"}""",
            )
            api.patchSubscription("s", buildJsonObject { put("is_paused", true); put("name", "n") })

            val request = server.takeRequest()
            assertEquals("PATCH", request.method)
            assertEquals("""{"is_paused":true,"name":"n"}""", request.body?.utf8())
        }

    @Test
    fun `delete 204 is a success and delete 404 is a Client failure with the detail`() =
        runBlocking<Unit> {
            server.enqueue(MockResponse.Builder().code(204).build())
            assertEquals(NetworkResult.Success(Unit), apiCallEmpty { api.deleteSubscription("s") })

            json("""{"detail":"subscription not found"}""", code = 404)
            val failure = assertIs<NetworkResult.Failure>(apiCallEmpty { api.deleteSubscription("s") })
            assertEquals(NetworkError.Client(404, "subscription not found"), failure.error)
        }

    @Test
    fun `a malformed body becomes a Serialization error`() =
        runBlocking<Unit> {
            json("""{"items":"not a list"}""")
            val failure = assertIs<NetworkResult.Failure>(apiCall { api.getSections() })
            assertIs<NetworkError.Serialization>(failure.error)
        }
}
