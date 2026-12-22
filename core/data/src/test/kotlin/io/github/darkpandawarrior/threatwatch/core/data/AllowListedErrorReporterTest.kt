package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AllowListedErrorReporterTest {
    private class Sink(val failing: Boolean = false) : CrashSink {
        val keys = mutableMapOf<String, String>()
        val thrown = mutableListOf<Throwable>()
        val logs = mutableListOf<String>()
        var user: String? = null

        override fun setCustomKey(key: String, value: String) {
            if (failing) error("firebase not initialised")
            keys[key] = value
        }

        override fun setUserId(id: String) { user = id }

        override fun log(message: String) { logs += message }

        override fun recordException(throwable: Throwable) {
            if (failing) error("firebase not initialised")
            thrown += throwable
        }
    }

    @Test
    fun `only allow-listed keys reach the backend, on setKey and on a non-fatal`() {
        val sink = Sink()
        val reporter = AllowListedErrorReporter(sink)
        reporter.setKey("screen", "FeedRoute")
        reporter.setKey("email", "a@b.c")
        reporter.setKey("fcm_token", "secret")
        reporter.recordNonFatal(RuntimeException("x"), mapOf("last_http_status" to "503", "endpoint" to "feed", "token" to "t"))
        assertEquals(mapOf("screen" to "FeedRoute", "last_http_status" to "503", "endpoint" to "feed"), sink.keys)
        assertEquals(1, sink.thrown.size)
    }

    @Test
    fun `an api non-fatal carries the endpoint and the kind of error`() {
        val sink = Sink()
        AllowListedErrorReporter(sink).convert(NetworkError.Server(503), "feed")
        assertEquals(mapOf("endpoint" to "feed", "error" to "Server"), sink.keys)
    }

    @Test
    fun `user id and breadcrumbs pass through`() {
        val sink = Sink()
        val reporter = AllowListedErrorReporter(sink)
        reporter.setUserId("install-uuid")
        reporter.log("hello")
        assertEquals("install-uuid", sink.user)
        assertEquals(listOf("hello"), sink.logs)
    }

    @Test
    fun `a failing backend never throws into the caller`() {
        val reporter = AllowListedErrorReporter(Sink(failing = true))
        reporter.setKey("backend", "fake")
        reporter.recordNonFatal(RuntimeException("x"), mapOf("screen" to "s"))
        assertTrue(true)
    }
}
