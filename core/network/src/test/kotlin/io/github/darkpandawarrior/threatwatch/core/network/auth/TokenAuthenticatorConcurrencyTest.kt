package io.github.darkpandawarrior.threatwatch.core.network.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Real OkHttp client, real [TokenAuthenticator], plain MockWebServer that accepts exactly one token value. */
class TokenAuthenticatorConcurrencyTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val server = MockWebServer()
    private val requests = AtomicInteger()
    private val staleArrivals = AtomicInteger()

    @Before
    fun setUp() {
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
        scope.cancel()
    }

    private fun session(source: TokenSource, initial: String = "old") =
        SessionManager(source, InMemoryFlagStore(), scope).also {
            runBlocking { it.signIn(AccessToken(initial)) }
        }

    private fun client(session: SessionManager) =
        OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(session))
            .authenticator(TokenAuthenticator(session))
            .build()

    /** 200 for "Bearer <valid>", else 401. When [holdStaleUntil] > 0, stale-token requests wait until that many have arrived. */
    private fun serve(valid: String, holdStaleUntil: Int = 0) {
        val gate = CountDownLatch(holdStaleUntil)
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests.incrementAndGet()
                    if (request.headers["Authorization"] == "Bearer $valid") {
                        return MockResponse.Builder().code(200).body("{}").build()
                    }
                    if (holdStaleUntil > 0 && staleArrivals.incrementAndGet() <= holdStaleUntil) {
                        gate.countDown()
                        gate.await(5, TimeUnit.SECONDS)
                    }
                    return MockResponse.Builder().code(401).body("""{"detail":"token expired"}""").build()
                }
            }
    }

    private fun call(client: OkHttpClient): Int =
        client.newCall(Request.Builder().url(server.url("/ping")).build()).execute().use { it.code }

    @Test
    fun `ten concurrent calls on an expired token trigger exactly one refresh and all succeed`() {
        val source = CountingTokenSource(delayMs = 300)
        val client = client(session(source))
        // Every stale request is held until all ten have reached the server, so all ten truly race the 401.
        serve(valid = "fresh", holdStaleUntil = 10)

        val pool = Executors.newFixedThreadPool(10)
        val results =
            try {
                (1..10).map { pool.submit<Int> { call(client) } }.map { it.get(20, TimeUnit.SECONDS) }
            } finally {
                pool.shutdownNow()
            }

        assertEquals(List(10) { 200 }, results)
        assertEquals(1, source.calls.get(), "single-flight: one refresh for ten 401s")
        assertEquals(20, requests.get(), "each of the ten calls was sent twice: stale token, then retried once")
    }

    @Test
    fun `a failing refresh leaves the 401 in place and does not loop`() {
        val source = CountingTokenSource(fail = true)
        val client = client(session(source))
        serve(valid = "never")

        assertEquals(401, call(client))
        assertEquals(1, source.calls.get())
        assertEquals(1, requests.get(), "no retry was sent because there was no new token")
    }

    @Test
    fun `a refresh that yields a still-rejected token retries once then gives up`() {
        val source = CountingTokenSource(issue = { "also-bad" })
        val client = client(session(source))
        serve(valid = "good")

        assertEquals(401, call(client))
        assertEquals(1, source.calls.get())
        assertEquals(2, requests.get(), "original plus exactly one retry")
    }

    @Test
    fun `a signed-out session never refreshes`() {
        val source = CountingTokenSource()
        val session = session(source)
        runBlocking { session.signOut() }
        serve(valid = "fresh")

        assertEquals(401, call(client(session)))
        assertEquals(0, source.calls.get())
        assertTrue(requests.get() <= 1)
    }
}
