package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList

/** The real Retrofit stack (so the JSON on the wire is the JSON the app sends) pointed at a local server. */
class ApiHarness : AutoCloseable {
    val server = MockWebServer().apply { start() }
    val api: ThreatWatchApi =
        NetworkFactory.api(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url.newBuilder().scheme("http").host(server.hostName).port(server.port).build()
                    chain.proceed(chain.request().newBuilder().url(url).build())
                }
                .build(),
        )

    fun enqueue(
        body: String,
        code: Int = 200,
    ) = server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body))

    override fun close() = server.shutdown()
}

class RecordingSink : SubscriptionErrorSink {
    val reports = CopyOnWriteArrayList<Pair<NetworkError, String>>()

    override fun report(
        error: NetworkError,
        operation: String,
    ) {
        reports += error to operation
    }
}

fun subJson(
    id: String,
    name: String = "Sub $id",
    paused: Boolean = false,
    updatedAt: String = "2026-10-23T12:25:58Z",
    cadence: String = """"cadence":"daily","cadence_time":"09:00:00"""",
    nextFireAt: String? = null,
) = """{"id":"$id","name":"$name","categories":["ransomware_activity"],"actors":[],"cadence_minute":null,$cadence,""" +
    """"timezone":"UTC","next_fire_at":${nextFireAt?.let { "\"$it\"" }},"is_paused":$paused,"created_at":"2026-10-23T12:25:58Z","updated_at":"$updatedAt"}"""

fun pageJson(
    items: List<String>,
    hasNext: Boolean,
    offset: Int = 0,
    extra: String = "",
) = """{"count":${items.size},"page":1,"size":${items.size},"total_pages":1,"limit":50,"offset":$offset,""" +
    """"has_next":$hasNext,"has_previous":false,$extra"items":[${items.joinToString(",")}]}"""

fun cardJson(key: String) =
    """{"activity_key":"$key","title":"T $key","published_ts":"2026-10-23T12:25:58Z","section_label":"Ransomware"}"""

fun model(
    id: String,
    paused: Boolean = false,
    updatedAt: String = "2026-10-23T12:25:58Z",
) = Subscription(
    id = id,
    name = "Sub $id",
    filters = SubscriptionFilters(),
    cadence = Cadence.Realtime,
    timezone = ZoneId.of("UTC"),
    nextFireAt = null,
    isPaused = paused,
    createdAt = Instant.parse("2026-10-23T12:25:58Z"),
    updatedAt = Instant.parse(updatedAt),
)
