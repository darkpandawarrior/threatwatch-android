package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.net.SocketTimeoutException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Auth, routing errors and the debug-screen controls, at the wire level. */
class FakeAuthAndControlsTest {
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(readTimeoutMs = 600) }

    @After fun tearDown() = h.close()

    private fun ping() = h.get("cyber-news/sections")

    @Test
    fun `missing, unknown, revoked and expired tokens all get 401 token expired`() {
        assertEquals(200, ping().code)

        h.token = null
        val missing = ping()
        assertEquals(401, missing.code)
        assertEquals("token expired", missing.str("detail"))

        h.token = "fake-never-issued"
        assertEquals(401, ping().code)
    }

    @Test
    fun `expireTokenNow revokes the current token until a refresh issues a new one`() {
        val old = h.token
        h.backend.expireTokenNow()
        assertEquals(401, ping().code)
        h.token = runBlockingRefresh()
        assertEquals(200, ping().code)
        assertTrue(h.token != old)
    }

    @Test
    fun `a token stops working after its ttl`() {
        h.backend.update { it.copy(tokenTtlSeconds = 60) }
        h.token = runBlockingRefresh()
        h.clock.advanceSeconds(59)
        assertEquals(200, ping().code)
        h.clock.advanceSeconds(2)
        assertEquals(401, ping().code)
    }

    @Test
    fun `refresh takes the configured time`() {
        val slow = FakeBackend(h.clock, refreshDelayMs = 1_000)
        val started = System.nanoTime()
        kotlinx.coroutines.runBlocking { slow.refresh() }
        assertTrue((System.nanoTime() - started) / 1_000_000 >= 990)
        slow.shutdown()
    }

    @Test
    fun `unknown paths are 404, wrong methods are 405 with Allow, bad bodies are 400`() {
        assertEquals(404, h.get("nothing-here").code)
        assertEquals(404, h.get("cyber-news/a/b/c").code)
        val wrong = h.post("cyber-news", "{}")
        assertEquals(405, wrong.code)
        assertEquals("GET", wrong.allow)
        assertEquals(405, h.delete("cyber-news/sections").code)
        assertEquals(405, h.call("PUT", "news-subscriptions/x", body = "{}").code)
        assertEquals(400, h.post("notification-devices", "<xml/>").code)
        // Outside the API prefix: not served, no auth involved.
        h.token = null
        assertEquals(404, h.exec(h.base.newBuilder().encodedPath("/elsewhere").build(), "GET").code)
    }

    @Test
    fun `forced 500 once fires one time and resets the control`() {
        h.backend.update { it.copy(failureMode = FailureMode.ServerError, failureScope = FailureScope.Once) }
        val failed = ping()
        assertEquals(500, failed.code)
        assertEquals("internal error", failed.str("detail"))
        assertEquals(FailureMode.None, h.backend.config.value.failureMode, "the debug screen sees it reset")
        assertEquals(200, ping().code)
    }

    @Test
    fun `forced 500 always keeps failing until switched off`() {
        h.backend.update { it.copy(failureMode = FailureMode.ServerError, failureScope = FailureScope.Always) }
        repeat(3) { assertEquals(500, ping().code) }
        h.backend.update { it.copy(failureMode = FailureMode.None) }
        assertEquals(200, ping().code)
    }

    @Test
    fun `forced 401 also revokes the token so the retry needs a real refresh`() {
        h.backend.update { it.copy(failureMode = FailureMode.Unauthorized, failureScope = FailureScope.Once) }
        assertEquals(401, ping().code)
        assertEquals(401, ping().code, "same token, now revoked, even though the one-shot failure is spent")
        h.token = runBlockingRefresh()
        assertEquals(200, ping().code)
    }

    @Test
    fun `forced timeout is a genuine read timeout, once or always`() {
        h.backend.update { it.copy(failureMode = FailureMode.Timeout, failureScope = FailureScope.Once) }
        assertFailsWith<SocketTimeoutException> { ping() }
        assertEquals(FailureMode.None, h.backend.config.value.failureMode)
        assertEquals(200, ping().code)

        h.backend.update { it.copy(failureMode = FailureMode.Timeout, failureScope = FailureScope.Always) }
        assertFailsWith<SocketTimeoutException> { ping() }
        assertFailsWith<SocketTimeoutException> { ping() }
    }

    @Test
    fun `latency delays the response by the configured amount`() {
        h.backend.update { it.copy(latencyMs = 0) }
        ping() // warm up the connection
        h.backend.update { it.copy(latencyMs = 300) }
        val started = System.nanoTime()
        assertEquals(200, ping().code)
        assertTrue((System.nanoTime() - started) / 1_000_000 >= 290)
    }

    @Test
    fun `an unauthenticated request is not delayed or counted as the forced failure`() {
        h.backend.update { it.copy(failureMode = FailureMode.ServerError, failureScope = FailureScope.Once) }
        h.token = null
        assertEquals(401, ping().code, "auth is checked before forced failures")
        assertEquals(FailureMode.ServerError, h.backend.config.value.failureMode, "still armed")
    }

    private fun runBlockingRefresh() = kotlinx.coroutines.runBlocking { h.backend.refresh().value }
}
