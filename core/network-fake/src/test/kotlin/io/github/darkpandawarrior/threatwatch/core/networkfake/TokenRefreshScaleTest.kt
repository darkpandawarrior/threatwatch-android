package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenSource
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Test
import java.time.Clock
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.time.measureTime

/**
 * 100 calls at once with a token the server no longer takes, 50 times over, through the app's own HTTP
 * stack and the fake backend: one refresh each round and every call answered. The seed picks which rounds
 * also restart the process (no token held at all) and which rounds have a refresh that fails.
 */
class TokenRefreshScaleTest {
    private val backend = FakeBackend(Clock.systemUTC(), refreshDelayMs = 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // One connection a caller, opened before the rounds: the in-process server's accept queue is 50 long, and
    // 100 connects in the same instant overflow it, which is the test server's limit and not the app's.
    private val connections = ConnectionPool(CALLS, 5, TimeUnit.MINUTES)
    private val refreshes = AtomicInteger()
    private val rejected = AtomicInteger()

    @Volatile
    private var failNext = false

    /** How long a refresh takes, so that the other 99 calls queue behind it. */
    @Volatile
    private var refreshMs = 0L

    private val source =
        object : TokenSource {
            override suspend fun refresh(): AccessToken {
                refreshes.incrementAndGet()
                if (failNext) {
                    // Held until every call has its 401, so each of them is waiting on this one refresh.
                    repeat(500) { if (rejected.get() < CALLS) delay(10) }
                    delay(200)
                    error("the identity provider is down")
                }
                delay(refreshMs)
                return backend.refresh()
            }
        }

    private val notSignedOut =
        object : SessionFlagStore {
            override val signedOut = flowOf(false)

            override suspend fun setSignedOut(value: Boolean) = Unit
        }

    private fun client(session: SessionManager): OkHttpClient =
        NetworkFactory.okHttpClient(
            BaseUrlInterceptor(backend),
            AuthInterceptor(session),
            TokenAuthenticator(session),
            logToConsole = false,
        ).newBuilder()
            .connectionPool(connections)
            .addNetworkInterceptor(
                Interceptor { chain -> chain.proceed(chain.request()).also { if (it.code == 401) rejected.incrementAndGet() } },
            )
            .build()

    private fun request() = Request.Builder().url("http://api.invalid/cyber-news/sections").build()

    @After
    fun close() {
        scope.cancel()
        backend.shutdown()
    }

    @Test
    fun `100 calls with a dead token cost one refresh, 50 times over`() {
        val seed = scaleSeed("token-refresh", 1001)
        val random = Random(seed)
        backend.update { it.copy(latencyMs = 0, tokenTtlSeconds = 3_600) }
        var session = SessionManager(source, notSignedOut, scope)
        var client = client(session)
        val pool = Executors.newFixedThreadPool(CALLS)
        var calls = 0
        var restarts = 0
        var failedRounds = 0
        var fewestRejected = CALLS

        fun round(): List<Int> {
            val barrier = CyclicBarrier(CALLS)
            val results =
                (1..CALLS).map {
                    pool.submit<Int> {
                        barrier.await()
                        client.newCall(request()).execute().use { response -> response.code }
                    }
                }.map { it.get(30, TimeUnit.SECONDS) }
            calls += results.size
            return results
        }

        val took =
            measureTime {
                // One call first, so there is a token to go stale.
                runBlocking { session.refreshAfter(null) }
                List(CALLS) { client.newCall(request()).execute() }.forEach { it.close() }
                repeat(ROUNDS) { index ->
                    val restart = random.nextInt(8) == 0
                    failNext = !restart && random.nextInt(6) == 0
                    refreshMs = random.nextLong(5, 40)
                    if (restart) {
                        restarts++
                        session = SessionManager(source, notSignedOut, scope)
                        client = client(session)
                    } else {
                        backend.expireTokenNow()
                    }
                    refreshes.set(0)
                    rejected.set(0)
                    val results = round()
                    assertEquals(1, refreshes.get(), "round $index, seed $seed: refreshes")
                    if (failNext) {
                        failedRounds++
                        assertEquals(List(CALLS) { 401 }, results, "round $index, seed $seed: every call keeps its own 401")
                        failNext = false
                        // The next call tries again, so a failed refresh does not wedge the session.
                        refreshes.set(0)
                        assertEquals(List(CALLS) { 200 }, round(), "round $index, seed $seed: after the failure")
                        assertEquals(1, refreshes.get(), "round $index, seed $seed: refreshes after the failure")
                    } else {
                        fewestRejected = minOf(fewestRejected, rejected.get())
                        assertEquals(List(CALLS) { 200 }, results, "round $index, seed $seed: answers")
                    }
                }
            }
        pool.shutdownNow()
        scaleResult(
            "token-refresh",
            "rounds=$ROUNDS calls=$calls restarts=$restarts failedRefreshRounds=$failedRounds " +
                "fewest401sInAGoodRound=$fewestRejected of $CALLS, one refresh in every round, $took",
        )
    }

    private companion object {
        const val CALLS = 100
        const val ROUNDS = 50
    }
}
