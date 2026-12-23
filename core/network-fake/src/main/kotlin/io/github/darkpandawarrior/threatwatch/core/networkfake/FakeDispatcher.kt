package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import io.github.darkpandawarrior.threatwatch.core.network.dto.FilterOptionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.FilterOptionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.NotificationDeviceDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.RevokeDeviceResponse
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionsDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryCardDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.HttpUrl
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit

/** Server-side JSON: nulls are written (`"revoked_at": null`) and defaults included, matching the document. */
private val ServerJson = Json {
    explicitNulls = true
    encodeDefaults = true
}

private class Reply(val code: Int, val body: String? = null, val allow: String? = null)

private inline fun <reified T> ok(value: T, code: Int = 200) = Reply(code, ServerJson.encodeToString(serializer<T>(), value))

private fun errorReply(code: Int, detail: String, field: String? = null, allow: String? = null) =
    Reply(
        code,
        ServerJson.encodeToString(
            JsonObject.serializer(),
            buildJsonObject {
                put("detail", detail)
                if (field != null) put("field", field)
            },
        ),
        allow,
    )

/**
 * The fake API. Every request is processed in a fixed order: authentication, then a forced failure if one
 * is armed, then the real handler, whose response is held back by the configured latency. So a write takes
 * effect at once and only the answer is late. Doing it in a real dispatcher behind a
 * real socket is what lets the app's whole HTTP stack (authenticator, timeouts, serialization) run unchanged.
 */
internal class FakeDispatcher(
    private val store: FakeStore,
    private val auth: FakeAuth,
    private val config: MutableStateFlow<BackendConfig>,
) : Dispatcher() {

    override fun dispatch(request: RecordedRequest): MockResponse {
        val url = request.url
        val segments = url.pathSegments.filter { it.isNotEmpty() }
        if (segments.size < 2 || segments[0] != "api" || segments[1] != "v1") return build(errorReply(404, "not found"), 0)

        if (!auth.isValid(request.headers["Authorization"])) return unauthorized()

        val settings = config.value
        when (consumeFailure()) {
            FailureMode.Unauthorized -> {
                auth.revokeAll() // so the retry with the old token fails too and the real refresh path runs
                return unauthorized()
            }
            FailureMode.ServerError -> return build(errorReply(500, "internal error"), 0)
            FailureMode.Timeout ->
                // Stall: accept the request, then never answer, so the client hits a genuine read timeout.
                return MockResponse.Builder().code(200).onResponseStart(SocketEffect.Stall).build()
            FailureMode.Offline -> return hangUp()
            else -> Unit
        }

        val reply =
            try {
                route(request.method, segments.drop(2), url, request.body?.utf8().orEmpty())
            } catch (e: ApiException) {
                errorReply(e.code, e.detail, e.field)
            } catch (e: Exception) {
                errorReply(500, "internal error")
            }
        // The handler has run: a write is in, and only the answer is lost.
        if (!settings.loseReplies) return build(reply, settings.latencyMs)
        store.repliesLost.incrementAndGet()
        return hangUp()
    }

    /**
     * Hang up mid-response: promise a body, then close before sending it. OkHttp throws an IOException (unexpected
     * end of stream), which the app maps to NoConnection. Closing BEFORE any response would be retried by OkHttp on
     * a fresh connection, and a one-shot failure would silently succeed.
     */
    private fun hangUp(): MockResponse = MockResponse.Builder().code(200).body("{}").onResponseBody(SocketEffect.CloseSocket()).build()

    private fun unauthorized(): MockResponse {
        auth.refused()
        return build(errorReply(401, "token expired"), 0)
    }

    /** Atomically take the armed failure; a [FailureScope.Once] failure is cleared by whoever wins the race. */
    private fun consumeFailure(): FailureMode {
        while (true) {
            val current = config.value
            if (current.failureMode == FailureMode.None) return FailureMode.None
            if (current.failureScope == FailureScope.Always) return current.failureMode
            if (config.compareAndSet(current, current.copy(failureMode = FailureMode.None))) return current.failureMode
        }
    }

    private fun build(reply: Reply, latencyMs: Long): MockResponse =
        MockResponse.Builder()
            .code(reply.code)
            .apply {
                if (reply.body != null) {
                    setHeader("Content-Type", "application/json")
                    body(reply.body)
                }
                if (reply.allow != null) setHeader("Allow", reply.allow)
                if (latencyMs > 0) headersDelay(latencyMs, TimeUnit.MILLISECONDS)
            }
            .build()

    // ---- routing -------------------------------------------------------------------------------------

    private fun route(method: String, path: List<String>, url: HttpUrl, body: String): Reply {
        fun only(allowed: String, handler: () -> Reply): Reply =
            if (method == allowed) handler() else errorReply(405, "method not allowed", allow = allowed)

        return when {
            path == listOf("cyber-news", "sections") -> only("GET") { sections(url) }
            path == listOf("cyber-news", "filter-options") -> only("GET") { filterOptions(url) }
            path == listOf("cyber-news") -> only("GET") { feed(url) }
            path.size == 2 && path[0] == "cyber-news" -> only("GET") { story(path[1], url) }
            path == listOf("notification-devices") -> only("POST") { registerDevice(body) }
            path.size == 2 && path[0] == "notification-devices" -> only("DELETE") { revokeDevice(path[1]) }
            path == listOf("news-subscriptions") ->
                when (method) {
                    "GET" -> listSubscriptions(url)
                    "POST" -> ok(subscriptionDto(store.createSubscription(parseObject(body))), 201)
                    else -> errorReply(405, "method not allowed", allow = "GET, POST")
                }
            path.size == 2 && path[0] == "news-subscriptions" ->
                when (method) {
                    "PATCH" -> ok(subscriptionDto(store.patchSubscription(path[1], parseObject(body))))
                    "DELETE" -> store.deleteSubscription(path[1]).let { Reply(204) }
                    else -> errorReply(405, "method not allowed", allow = "PATCH, DELETE")
                }
            path.size == 3 && path[0] == "news-subscriptions" && path[2] == "matches" -> only("GET") { matches(path[1], url) }
            path.size == 4 && path[0] == "news-subscriptions" && path[2] == "matches" -> only("GET") { matchedStory(path[1], path[3], url) }
            path.size == 5 && path[0] == "news-subscriptions" && path[2] == "windows" && path[4] == "matches" ->
                only("GET") { windowMatches(path[1], path[3], url) }
            else -> errorReply(404, "not found")
        }
    }

    private fun parseObject(body: String): JsonObject =
        try {
            ServerJson.parseToJsonElement(body) as? JsonObject ?: throw ApiException(400, "request body must be a JSON object")
        } catch (e: SerializationException) {
            throw ApiException(400, "malformed request body")
        }

    // ---- query helpers -------------------------------------------------------------------------------

    private fun HttpUrl.intParam(name: String, default: Int, range: IntRange): Int {
        val raw = queryParameter(name) ?: return default
        val value = raw.toIntOrNull()
        if (value == null || value !in range) invalid("$name must be between ${range.first} and ${range.last}", name)
        return value
    }

    private fun HttpUrl.boolParam(name: String): Boolean? {
        val raw = queryParameter(name) ?: return null
        return raw.toBooleanStrictOrNull() ?: invalid("$name must be true or false", name)
    }

    private fun HttpUrl.instantParam(name: String, endOfDay: Boolean): Instant? {
        val raw = queryParameter(name) ?: return null
        try {
            return Instant.parse(raw)
        } catch (_: DateTimeParseException) {
            // fall through to a plain date
        }
        try {
            return LocalDate.parse(raw).let { if (endOfDay) it.plusDays(1).atStartOfDay().minusSeconds(1) else it.atStartOfDay() }.toInstant(ZoneOffset.UTC)
        } catch (_: DateTimeParseException) {
            invalid("$name must be an ISO 8601 date or timestamp", name)
        }
    }

    private fun Boolean?.orDefault(default: Boolean) = this ?: default

    // ---- handlers ------------------------------------------------------------------------------------

    private fun sections(url: HttpUrl): Reply {
        val newest = store.stories.groupBy { it.sectionKey }.mapValues { (_, v) -> v.maxOf { it.publishedAt } }
        val sorted =
            when (url.queryParameter("sort")) {
                null -> SECTIONS.sortedBy { it.second.lowercase() }
                "desc" -> SECTIONS.sortedByDescending { newest[it.first] }
                "asc" -> SECTIONS.sortedBy { newest[it.first] }
                else -> invalid("sort must be asc or desc", "sort")
            }
        return ok(SectionsDto(sorted.map { SectionDto(it.first, it.second) }))
    }

    /** Doc gap: the sort key of `filter-options` is unspecified. The fake orders by newest story carrying the value. */
    private fun filterOptions(url: HttpUrl): Reply {
        val field = url.queryParameter("field") ?: invalid("field is required", "field")
        if (field !in FILTER_FIELDS) invalid("field must be one of ${FILTER_FIELDS.joinToString()}", "field")
        val prefix = url.queryParameter("q").orEmpty()
        val asc =
            when (url.queryParameter("sort")) {
                null, "desc" -> false
                "asc" -> true
                else -> invalid("sort must be asc or desc", "sort")
            }
        // value -> (label, newest story time)
        val options = LinkedHashMap<String, Pair<String, Instant>>()
        for (story in store.stories) {
            for (value in story.valuesFor(field)) {
                val label = if (field == "categories") story.sectionLabel else value
                val existing = options[value]
                if (existing == null || story.publishedAt.isAfter(existing.second)) options[value] = label to story.publishedAt
            }
        }
        val filtered = options.entries.filter { it.value.first.startsWith(prefix, ignoreCase = true) }
        val ordered = filtered.sortedWith(compareBy<Map.Entry<String, Pair<String, Instant>>> { it.value.second }.let { if (asc) it else it.reversed() }.thenBy { it.value.first })
        return ok(FilterOptionsDto(ordered.map { FilterOptionDto(it.key, it.value.first) }))
    }

    private fun feed(url: HttpUrl): Reply {
        val limit = url.intParam("limit", 20, 1..50)
        val offset = url.intParam("offset", 0, 0..10_000)
        val expand = url.boolParam("is_expand").orDefault(false)
        val from = url.instantParam("published_from", endOfDay = false)
        val to = url.instantParam("published_to", endOfDay = true)
        val isRansomware = url.boolParam("is_ransomware")
        val hasActor = url.boolParam("has_actor")
        val q = url.queryParameter("q")?.trim().orEmpty()

        fun anyOf(name: String, have: List<String>): Boolean {
            val wanted = url.queryParameterValues(name).filterNotNull()
            return wanted.isEmpty() || have.any { h -> wanted.any { it.equals(h, ignoreCase = true) } }
        }

        val hits =
            store.stories.filter { s ->
                anyOf("section_key", listOf(s.sectionKey)) && anyOf("actor_names", s.actorNames) && anyOf("malware", s.malware) &&
                    anyOf("tools", s.tools) && anyOf("techniques", s.techniques) && anyOf("cves", s.cves) &&
                    anyOf("vendors", s.vendors) && anyOf("products", s.products) && anyOf("target_sectors", s.targetSectors) &&
                    anyOf("target_countries", s.targetCountries) && anyOf("source", listOf(s.source)) &&
                    anyOf("confidence", listOf(s.confidence)) && anyOf("tlp", listOf(s.tlp)) &&
                    (isRansomware == null || s.isRansomware == isRansomware) &&
                    (hasActor == null || s.actorNames.isNotEmpty() == hasActor) &&
                    (from == null || !s.publishedAt.isBefore(from)) && (to == null || !s.publishedAt.isAfter(to)) &&
                    (q.isEmpty() || (listOf(s.title, s.atAGlance, s.summary) + s.actorNames + s.malware + s.cves).any { it.contains(q, ignoreCase = true) })
            }
        val paged = paginate(hits, limit, offset)
        return if (expand) ok(pageDto(paged, true) { storyDto(it) }) else ok(pageDto(paged, false) { cardDto(it) })
    }

    private fun story(key: String, url: HttpUrl): Reply {
        val story = store.story(key)
        return if (url.boolParam("is_expand").orDefault(true)) ok(storyDto(story)) else ok(cardDto(story))
    }

    private fun registerDevice(body: String): Reply = ok(deviceDto(store.registerDevice(parseObject(body))))

    private fun revokeDevice(id: String): Reply = store.revokeDevice(id).let { ok(RevokeDeviceResponse("revoked")) }

    private fun listSubscriptions(url: HttpUrl): Reply {
        val paged = store.listSubscriptions(url.intParam("limit", 20, 1..50), url.intParam("offset", 0, 0..10_000))
        return ok(pageDto(paged, null) { subscriptionDto(it) })
    }

    private fun matches(subscriptionId: String, url: HttpUrl): Reply {
        val limit = url.intParam("limit", 20, 1..50)
        val offset = url.intParam("offset", 0, 0..10_000)
        val subscription = store.subscription(subscriptionId)
        return ok(pageDto(paginate(store.matches(subscription), limit, offset), null) { cardDto(it) })
    }

    private fun matchedStory(subscriptionId: String, key: String, url: HttpUrl): Reply {
        val story = store.matchedStory(store.subscription(subscriptionId), key)
        return if (url.boolParam("is_expand").orDefault(true)) ok(storyDto(story)) else ok(cardDto(story))
    }

    private fun windowMatches(subscriptionId: String, windowId: String, url: HttpUrl): Reply {
        val limit = url.intParam("limit", 20, 1..50)
        val offset = url.intParam("offset", 0, 0..10_000)
        store.subscription(subscriptionId)
        val (window, stories) = store.window(subscriptionId, windowId)
        val p = paginate(stories, limit, offset)
        return ok(
            WindowMatchesDto(
                count = p.count, page = p.page, size = p.limit, totalPages = p.totalPages, limit = p.limit, offset = p.offset,
                hasNext = p.hasNext, hasPrevious = p.hasPrevious,
                window = WindowDto(window.id, window.startAt.toString(), window.endAt.toString(), window.storyKeys.size, window.sentAt.toString()),
                items = p.items.map(::cardDto),
            ),
        )
    }

    // ---- mapping to the shared wire DTOs -------------------------------------------------------------

    private fun <S, T> pageDto(p: Paged<S>, isExpand: Boolean?, map: (S) -> T) =
        PageDto(p.count, p.page, p.limit, p.totalPages, p.limit, p.offset, p.hasNext, p.hasPrevious, isExpand, p.items.map(map))

    private fun cardDto(s: FakeStory) =
        StoryCardDto(s.key, s.title, s.atAGlance, s.publishedAt.toString(), s.sectionLabel, s.readTimeMinutes)

    private fun storyDto(s: FakeStory) =
        StoryDto(
            s.key, s.title, s.summary, s.source, s.sourceUrl, s.tlp, s.isRansomware, s.actorNames, s.sectionLabel, s.malware,
            s.tools, s.techniques, s.cves, s.vendors, s.products, s.targetSectors, s.targetCountries, s.publishedAt.toString(),
            s.analystObservation, s.atAGlance, s.howTheAttackWorks, s.readTimeMinutes,
        )

    private fun deviceDto(d: FakeDevice) =
        NotificationDeviceDto(d.id, d.platform, d.label, d.createdAt.toString(), d.updatedAt.toString(), d.lastSeenAt.toString(), d.revokedAt?.toString())

    private fun subscriptionDto(s: FakeSubscription): SubscriptionDto {
        fun f(name: String) = s.filters[name].orEmpty()
        return SubscriptionDto(
            id = s.id, name = s.name, categories = f("categories"), actors = f("actors"), ransomwareFamilies = f("ransomware_families"),
            products = f("products"), tools = f("tools"), techniques = f("techniques"), vendors = f("vendors"),
            targetSectors = f("target_sectors"), targetCountries = f("target_countries"),
            cadence = s.cadence.kind, cadenceMinute = s.cadence.minute, cadenceTime = s.cadence.time?.wire(),
            cadenceDayOfWeek = s.cadence.dayOfWeek, cadenceDayOfMonth = s.cadence.dayOfMonth, cadenceMonth = s.cadence.month,
            timezone = s.timezone, nextFireAt = s.nextFireAt.toString(), isPaused = s.isPaused,
            createdAt = s.createdAt.toString(), updatedAt = s.updatedAt.toString(),
        )
    }
}
