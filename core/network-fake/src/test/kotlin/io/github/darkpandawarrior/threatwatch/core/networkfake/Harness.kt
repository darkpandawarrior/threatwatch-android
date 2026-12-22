package io.github.darkpandawarrior.threatwatch.core.networkfake

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/** A clock the test can move, so token expiry and `updated_at` are deterministic. */
class MutableClock(var now: Instant = Instant.parse("2026-12-21T10:00:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this

    override fun instant(): Instant = now

    fun advanceSeconds(seconds: Long) {
        now = now.plusSeconds(seconds)
    }
}

class Resp(val code: Int, val text: String, val allow: String?) {
    val json: JsonObject get() = Json.parseToJsonElement(text).jsonObject
    val items: JsonArray get() = json.getValue("items").jsonArray

    fun str(name: String): String? = json[name]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.content
}

fun JsonElement.s(name: String): String = jsonObject.getValue(name).jsonPrimitive.content

/** A started [FakeBackend] and a plain OkHttp client with a bearer header, for wire-level assertions. */
internal class Harness(
    val clock: MutableClock = MutableClock(),
    readTimeoutMs: Long = 10_000,
    /** Where the publishing position is kept; two harnesses on one file are one install restarted. */
    publishedLog: File? = null,
) {
    val backend = FakeBackend(clock, refreshDelayMs = 0, publishedLog = publishedLog)
    init {
        backend.update { it.copy(latencyMs = 0) } // the 300 ms default would make every test slow
    }

    val base: HttpUrl = runBlocking { backend.baseUrl() }
    var token: String? = runBlocking { backend.refresh().value }
    internal val store: FakeStore get() = backend.store

    val client: OkHttpClient =
        OkHttpClient.Builder()
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .addInterceptor { chain ->
                val t = token
                chain.proceed(if (t == null) chain.request() else chain.request().newBuilder().header("Authorization", "Bearer $t").build())
            }
            .build()

    fun close() = backend.shutdown()

    fun refreshToken() {
        token = runBlocking { backend.refresh().value }
    }

    fun call(method: String, path: String, query: List<Pair<String, String>> = emptyList(), body: String? = null): Resp {
        val url = base.newBuilder().apply {
            // `path` is relative to /api/v1/
            addEncodedPathSegments(path.trimStart('/'))
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        return exec(url, method, body)
    }

    fun exec(url: HttpUrl, method: String, body: String? = null): Resp {
        val requestBody = body?.toRequestBody("application/json".toMediaType()) ?: if (method in setOf("POST", "PATCH", "PUT")) "".toRequestBody() else null
        client.newCall(Request.Builder().url(url).method(method, requestBody).build()).execute().use {
            return Resp(it.code, it.body.string(), it.header("Allow"))
        }
    }

    fun get(path: String, vararg query: Pair<String, String>) = call("GET", path, query.toList())

    fun post(path: String, body: String) = call("POST", path, body = body)

    fun patch(path: String, body: String) = call("PATCH", path, body = body)

    fun delete(path: String) = call("DELETE", path)
}
