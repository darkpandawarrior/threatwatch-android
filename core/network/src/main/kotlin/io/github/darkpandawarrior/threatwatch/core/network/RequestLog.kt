package io.github.darkpandawarrior.threatwatch.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/**
 * One finished (or failed) request, as the debug screen shows it. [headers] and the bodies are `null`/empty in a
 * build without the debug menu: only method, URL and status are kept there, because nothing can show the rest.
 * The status also feeds the `last_http_status` crash key.
 */
data class LoggedRequest(
    val id: Long,
    val method: String,
    val url: String,
    val status: Int?,
    val durationMs: Long,
    val failure: String?,
    val headers: List<Pair<String, String>> = emptyList(),
    val requestBody: String? = null,
    val responseBody: String? = null,
)

/**
 * The last [capacity] requests, newest first, plus the status of the most recent response. A ring in memory:
 * nothing is written to disk. [keepDetail] (headers and bodies) is true only in builds that have the
 * debug menu.
 */
class RequestLog(
    private val capacity: Int = 50,
    val keepDetail: Boolean = false,
) {
    private val ids = AtomicLong()
    private val _entries = MutableStateFlow<List<LoggedRequest>>(emptyList())
    val entries: StateFlow<List<LoggedRequest>> = _entries.asStateFlow()

    private val _lastStatus = MutableStateFlow<Int?>(null)

    /** HTTP status of the latest response (null before the first, and not changed by a request recorded as failed). */
    val lastStatus: StateFlow<Int?> = _lastStatus.asStateFlow()

    fun nextId(): Long = ids.incrementAndGet()

    fun record(entry: LoggedRequest) {
        _entries.update { (listOf(entry) + it).take(capacity) }
        entry.status?.let { _lastStatus.value = it }
    }

    fun clear() {
        _entries.value = emptyList()
    }
}

/** Pure redaction and cURL rendering, so the rules are unit-tested without a socket. */
object RequestLogFormat {
    const val BEARER_PLACEHOLDER = "Bearer \$TOKEN"
    const val REDACTED = "[redacted]"
    const val MAX_BODY = 4_096

    private val sensitiveHeaders = setOf("authorization", "proxy-authorization", "cookie", "set-cookie")
    private val sensitiveKeys = listOf("token", "access_token", "refresh_token", "id_token", "fcm_token", "password", "secret", "api_key", "authorization")
    private val jsonSecret = Regex("(\"(?:${sensitiveKeys.joinToString("|")})\"\\s*:\\s*)\"[^\"]*\"", RegexOption.IGNORE_CASE)
    private val querySecret = Regex("([?&](?:${sensitiveKeys.joinToString("|")})=)[^&]*", RegexOption.IGNORE_CASE)

    /** The bearer becomes a literal `$TOKEN` (so a copied cURL line works with the shell's own variable); other secrets are blanked. */
    fun header(name: String, value: String): String =
        when {
            name.equals("authorization", ignoreCase = true) && value.startsWith("Bearer ", ignoreCase = true) -> BEARER_PLACEHOLDER
            name.lowercase() in sensitiveHeaders -> REDACTED
            else -> value
        }

    /** Takes the whole body: redacted first and cut second, or a secret cut in half would no longer be recognised. */
    fun body(text: String): String = jsonSecret.replace(text) { "${it.groupValues[1]}\"$REDACTED\"" }.take(MAX_BODY)

    fun url(raw: String): String = querySecret.replace(raw) { "${it.groupValues[1]}$REDACTED" }

    /** `curl` for [entry], with the bearer as `"Authorization: Bearer $TOKEN"` (double quotes so `$TOKEN` expands). */
    fun curl(entry: LoggedRequest): String {
        fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
        return buildString {
            append("curl -X ${entry.method} ${q(entry.url)}")
            entry.headers.forEach { (n, v) ->
                if (v == BEARER_PLACEHOLDER) append(" -H \"$n: $v\"") else append(" -H ${q("$n: $v")}")
            }
            entry.requestBody?.takeIf { it.isNotEmpty() }?.let { append(" --data-raw ${q(it)}") }
        }
    }
}

/**
 * Added LAST in the client so it sees the request exactly as it goes out (rewritten URL, bearer attached). A
 * failure is recorded with the exception class only, never its message: no response at all, or, where the
 * log keeps detail, a body that stops short after the status line.
 *
 * Being an application interceptor it runs once per call, above OkHttp's own retries, so a 401 that the
 * authenticator recovered from is read back from the final response's `priorResponse` chain (which has no bodies).
 */
class RequestLogInterceptor(private val log: RequestLog) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.nanoTime()
        val detail = log.keepDetail
        val requestBody =
            if (detail) {
                request.body?.takeIf { !it.isOneShot() && !it.isDuplex() }?.let { body ->
                    runCatching { Buffer().also(body::writeTo).readUtf8() }.getOrNull()?.let(RequestLogFormat::body)
                }
            } else {
                null
            }
        val ms = { (System.nanoTime() - started) / 1_000_000 }
        try {
            val response = chain.proceed(request)
            generateSequence(response.priorResponse) { it.priorResponse }.toList().asReversed().forEach { prior ->
                record(prior.request, prior.code, prior.receivedResponseAtMillis - prior.sentRequestAtMillis, requestBody = requestBody)
            }
            var failure: String? = null
            val responseBody =
                if (detail) {
                    try {
                        RequestLogFormat.body(response.peekBody(Long.MAX_VALUE).string())
                    } catch (e: IOException) {
                        // The caller gets the same exception when it reads the body.
                        failure = e.javaClass.simpleName
                        null
                    }
                } else {
                    null
                }
            // response.request, not the chain's: it carries the bearer the authenticator added for a retry.
            record(response.request, response.code.takeIf { failure == null }, ms(), failure = failure, requestBody = requestBody, responseBody = responseBody)
            return response
        } catch (e: IOException) {
            record(request, null, ms(), failure = e.javaClass.simpleName, requestBody = requestBody)
            throw e
        }
    }

    private fun record(
        request: Request,
        status: Int?,
        durationMs: Long,
        failure: String? = null,
        requestBody: String? = null,
        responseBody: String? = null,
    ) {
        val headers = if (log.keepDetail) request.headers.map { (n, v) -> n to RequestLogFormat.header(n, v) } else emptyList()
        val url = RequestLogFormat.url(request.url.toString())
        log.record(LoggedRequest(log.nextId(), request.method, url, status, durationMs, failure, headers, requestBody, responseBody))
    }
}
