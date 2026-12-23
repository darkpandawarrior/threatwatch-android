package io.github.darkpandawarrior.threatwatch.core.network

import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.CountingTokenSource
import io.github.darkpandawarrior.threatwatch.core.network.auth.InMemoryFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Test
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RequestLogTest {
    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() {
        server.close()
        scope.cancel()
    }

    private fun client(
        log: RequestLog,
        logger: HttpLoggingInterceptor.Logger? = null,
        token: String? = "s3cr3t-bearer",
    ): okhttp3.OkHttpClient {
        server.start()
        val base = server.url("/api/v1/")
        val provider = object : BaseUrlProvider { override suspend fun baseUrl(): HttpUrl = base }
        val session = SessionManager(CountingTokenSource(), InMemoryFlagStore(), scope)
        runBlocking { session.signIn(token?.let { AccessToken(it) }) }
        return NetworkFactory.okHttpClient(
            BaseUrlInterceptor(provider),
            AuthInterceptor(session),
            TokenAuthenticator(session),
            logToConsole = logger != null,
            requestLog = log,
            logger = logger ?: HttpLoggingInterceptor.Logger.DEFAULT,
        )
    }

    private fun get(c: okhttp3.OkHttpClient, path: String = "/api/v1/ping") = c.newCall(Request.Builder().url("http://x.invalid$path").build()).execute().use { it.code }

    @Test
    fun `a request is recorded with status, and the bearer never appears, only the placeholder`() {
        val log = RequestLog(keepDetail = true)
        val c = client(log)
        server.enqueue(MockResponse.Builder().code(200).body("""{"token":"abc","ok":true}""").build())
        assertEquals(200, get(c))
        val e = log.entries.value.single()
        assertEquals(200, e.status)
        assertEquals(200, log.lastStatus.value)
        assertEquals("Bearer \$TOKEN", e.headers.single { it.first.equals("Authorization", true) }.second)
        assertFalse(e.toString().contains("s3cr3t-bearer"))
        assertEquals("""{"token":"[redacted]","ok":true}""", e.responseBody)
    }

    @Test
    fun `a log told to keep no detail keeps no headers and no bodies`() {
        val log = RequestLog(keepDetail = false)
        val c = client(log)
        server.enqueue(MockResponse.Builder().code(500).body("""{"detail":"boom"}""").build())
        get(c)
        val e = log.entries.value.single()
        assertEquals(500, e.status)
        assertTrue(e.headers.isEmpty())
        assertNull(e.requestBody)
        assertNull(e.responseBody)
    }

    @Test
    fun `a dropped connection is recorded as a failure with the class name and leaves lastStatus alone`() {
        val log = RequestLog(keepDetail = true)
        val c = client(log)
        server.enqueue(MockResponse.Builder().code(204).build())
        get(c)
        server.close()
        runCatching { get(c) }
        val newest = log.entries.value.first()
        assertNull(newest.status)
        assertNotNull(newest.failure)
        assertEquals(204, log.lastStatus.value)
    }

    @Test
    fun `a response whose body never arrives is recorded as a failure, and the caller still gets the exception`() {
        val log = RequestLog(keepDetail = true)
        val c = client(log)
        // What the fake server's Offline scenario sends: the status line, then a closed socket instead of the body.
        server.enqueue(MockResponse.Builder().code(200).body("{}").onResponseBody(SocketEffect.CloseSocket()).build())
        assertFailsWith<IOException> { c.newCall(Request.Builder().url("http://x.invalid/ping").build()).execute().use { it.body.string() } }
        val entry = log.entries.value.single()
        assertNull(entry.status)
        assertNotNull(entry.failure)
        assertNull(entry.responseBody)
        assertNull(log.lastStatus.value)
    }

    @Test
    fun `a 401 the client recovered from is still in the log`() {
        val log = RequestLog(keepDetail = true)
        val c = client(log)
        server.enqueue(MockResponse.Builder().code(401).body("""{"detail":"token expired"}""").build())
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        assertEquals(200, get(c))
        assertEquals(listOf(200, 401), log.entries.value.map { it.status }, "newest first")
        assertEquals(200, log.lastStatus.value)
        assertFalse(log.entries.value.toString().contains("s3cr3t-bearer"))
    }

    @Test
    fun `a bearer the authenticator added on the retry is in the retry's entry and its curl line`() {
        val log = RequestLog(keepDetail = true)
        // No token yet, as on the first call after the process starts.
        val c = client(log, token = null)
        server.enqueue(MockResponse.Builder().code(401).build())
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        assertEquals(200, get(c))
        server.takeRequest()
        val sent = assertNotNull(server.takeRequest().headers["Authorization"]).removePrefix("Bearer ")
        val (retry, first) = log.entries.value
        assertEquals(listOf("Authorization" to RequestLogFormat.BEARER_PLACEHOLDER), retry.headers)
        assertTrue(first.headers.isEmpty())
        assertTrue("""-H "Authorization: Bearer ${'$'}TOKEN"""" in RequestLogFormat.curl(retry))
        assertFalse(sent in log.entries.value.toString())
        assertFalse(sent in RequestLogFormat.curl(retry))
    }

    @Test
    fun `the debug build's console log never carries the push token or the bearer`() {
        val printed = java.util.Collections.synchronizedList(mutableListOf<String>())
        val c = client(RequestLog(), logger = { printed += it })
        server.enqueue(MockResponse.Builder().code(201).body("""{"fcm_token":"push-token-123"}""").build())
        val body = """{"fcm_token":"push-token-123"}""".toRequestBody("application/json".toMediaType())
        c.newCall(Request.Builder().url("http://x.invalid/notification-devices").post(body).build()).execute().use { it.body.string() }
        val text = printed.joinToString("\n")
        assertTrue("/notification-devices" in text, "the request line is still logged")
        assertFalse("push-token-123" in text, text)
        assertFalse("s3cr3t-bearer" in text, text)
    }

    /** A secret whose value starts just before the size limit, so a cut there leaves its first characters and no closing quote. */
    private val straddling = """{"pad":"${"x".repeat(RequestLogFormat.MAX_BODY - 30)}","token":"straddling-secret-value"}"""

    @Test
    fun `a secret that straddles the size limit is redacted before the body is cut`() {
        val shown = RequestLogFormat.body(straddling)
        assertFalse("straddling" in shown, shown.takeLast(40))
        assertTrue(shown.length <= RequestLogFormat.MAX_BODY)
    }

    @Test
    fun `neither logged body keeps the start of a secret that straddles the limit`() {
        val log = RequestLog(keepDetail = true)
        val c = client(log)
        server.enqueue(MockResponse.Builder().code(200).body(straddling).build())
        val request = Request.Builder().url("http://x.invalid/ping").post(straddling.toRequestBody("application/json".toMediaType())).build()
        val received = c.newCall(request).execute().use { it.body.string() }
        val entry = log.entries.value.single()
        assertFalse("straddling" in entry.requestBody.orEmpty())
        assertFalse("straddling" in entry.responseBody.orEmpty())
        assertEquals(straddling, received, "the caller still reads the whole body")
    }

    @Test
    fun `the ring keeps the newest 50`() {
        val log = RequestLog(capacity = 50)
        repeat(60) { log.record(LoggedRequest(log.nextId(), "GET", "u$it", 200, 1, null)) }
        assertEquals(50, log.entries.value.size)
        assertEquals("u59", log.entries.value.first().url)
        assertEquals("u10", log.entries.value.last().url)
    }

    @Test
    fun `redaction blanks secret json keys, query params and cookie headers`() {
        assertEquals("""{"fcm_token":"[redacted]","device_label":"Pixel"}""", RequestLogFormat.body("""{"fcm_token":"abc123","device_label":"Pixel"}"""))
        assertEquals("""{"Access_Token" : "[redacted]"}""", RequestLogFormat.body("""{"Access_Token" : "zzz"}"""))
        assertEquals("http://h/x?token=[redacted]&page=2", RequestLogFormat.url("http://h/x?token=abc&page=2"))
        assertEquals("[redacted]", RequestLogFormat.header("Cookie", "a=b"))
        assertEquals("[redacted]", RequestLogFormat.header("Authorization", "Basic xyz"))
        assertEquals("application/json", RequestLogFormat.header("Content-Type", "application/json"))
    }

    @Test
    fun `copy as curl shows the bearer as a shell variable and escapes quotes`() {
        val e =
            LoggedRequest(
                1, "POST", "http://h/api/v1/devices", 201, 5, null,
                headers = listOf("Authorization" to RequestLogFormat.BEARER_PLACEHOLDER, "Content-Type" to "application/json"),
                requestBody = """{"device_label":"Sid's phone"}""",
            )
        val curl = RequestLogFormat.curl(e)
        assertTrue(curl.startsWith("curl -X POST 'http://h/api/v1/devices'"))
        assertTrue("""-H "Authorization: Bearer ${'$'}TOKEN"""" in curl)
        assertTrue("-H 'Content-Type: application/json'" in curl)
        assertTrue("""--data-raw '{"device_label":"Sid'\''s phone"}'""" in curl)
    }
}
