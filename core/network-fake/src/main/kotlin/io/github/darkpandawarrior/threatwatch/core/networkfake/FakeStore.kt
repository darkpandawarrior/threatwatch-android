package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.PlantedStory
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

/** A failure the server reports as `{"detail": ..., "field": ...}`. */
internal class ApiException(val code: Int, val detail: String, val field: String? = null) : Exception(detail)

internal fun invalid(detail: String, field: String? = null): Nothing = throw ApiException(422, detail, field)

internal fun notFound(what: String): Nothing = throw ApiException(404, "$what not found")

/** The nine subscription filter names. They differ from the feed query names; see [FakeStory.valuesFor]. */
internal val FILTER_FIELDS =
    listOf("categories", "actors", "ransomware_families", "products", "tools", "techniques", "vendors", "target_sectors", "target_countries")

internal fun FakeStory.valuesFor(field: String): List<String> =
    when (field) {
        "categories" -> listOf(sectionKey)
        "actors" -> actorNames
        "ransomware_families" -> malware
        "products" -> products
        "tools" -> tools
        "techniques" -> techniques
        "vendors" -> vendors
        "target_sectors" -> targetSectors
        "target_countries" -> targetCountries
        else -> emptyList()
    }

/** Values inside one filter are OR-ed, different filters AND-ed, case-insensitive. */
internal fun FakeStory.matches(filters: Map<String, List<String>>): Boolean =
    filters.all { (field, wanted) ->
        wanted.isEmpty() || valuesFor(field).any { have -> wanted.any { it.equals(have, ignoreCase = true) } }
    }

internal data class FakeSubscription(
    val id: String,
    val name: String,
    val filters: Map<String, List<String>>,
    val cadence: CadenceSpec,
    val timezone: String,
    val nextFireAt: Instant,
    val isPaused: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deleted: Boolean = false,
)

internal data class FakeWindow(
    val id: String,
    val subscriptionId: String,
    val startAt: Instant,
    val endAt: Instant,
    val sentAt: Instant,
    val storyKeys: List<String>,
)

internal data class FakeDevice(
    val id: String,
    val platform: String,
    val fcmToken: String,
    val label: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val lastSeenAt: Instant,
    val revokedAt: Instant?,
)

internal data class Paged<T>(
    val items: List<T>,
    val count: Int,
    val page: Int,
    val totalPages: Int,
    val limit: Int,
    val offset: Int,
    val hasNext: Boolean,
    val hasPrevious: Boolean,
)

internal fun <T> paginate(all: List<T>, limit: Int, offset: Int): Paged<T> =
    Paged(
        items = all.drop(offset).take(limit),
        count = all.size,
        page = offset / limit + 1,
        totalPages = (all.size + limit - 1) / limit,
        limit = limit,
        offset = offset,
        hasNext = offset + limit < all.size,
        hasPrevious = offset > 0,
    )

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss")

/**
 * The server's state. A story never changes, and new ones are published about every [PUBLISH_EVERY] from the first
 * time the list is read. What has been published is written to [publishedLog], because the app keeps those stories:
 * the next process goes on from there. Everything else is for the process lifetime only. Subscriptions, windows and
 * devices change under [lock] because requests arrive on MockWebServer's connection threads.
 */
internal class FakeStore(private val clock: Clock, private val publishedLog: File? = null) {
    private val lock = Any()
    private val seededAt = clock.instant()
    private val seeded: List<FakeStory> = seedStories(seededAt)
    private val toPublish by lazy { storiesToPublish(seeded) }

    /** When each story went out, oldest first. Its place here says which story it was. */
    // ponytail: grows by one line per story and is rewritten whole; a demo install never gets big enough to care.
    private val publishedAt: MutableList<Instant> by lazy { readLog().toMutableList() }
    private var nextDue: Instant? = null
    private var all: List<FakeStory>? = null

    /** Older stories added by [resize], and the subscriptions it added. */
    private var older: List<FakeStory> = emptyList()

    /** How many [older] stories are wanted. They are made when the list is next read, off the caller's thread. */
    @Volatile
    private var olderWanted = 0
    private val added = mutableListOf<String>()

    /** Newest first: everything published so far and the seed. */
    val stories: List<FakeStory>
        get() =
            synchronized(lock) {
                publishDue()
                if (older.size != olderWanted) {
                    older = olderStories(seededAt, olderWanted)
                    all = null
                }
                all ?: (publishedAt.mapIndexed(::published) + seeded + older)
                    .sortedWith(compareByDescending<FakeStory> { it.publishedAt }.thenBy { it.key })
                    .also { all = it }
            }

    /**
     * Grows or shrinks the data to [storyCount] stories and [subscriptionCount] subscriptions, never below what is
     * seeded. The extra stories are older than the seed, so the newest page stays as it was. Subscriptions made in
     * the app are kept and are not counted.
     */
    fun resize(
        storyCount: Int,
        subscriptionCount: Int,
    ) {
        olderWanted = (storyCount - seeded.size).coerceAtLeast(0)
        synchronized(lock) {
            val wanted = (subscriptionCount - BackendConfig.SEEDED_SUBSCRIPTIONS).coerceAtLeast(0)
            while (added.size > wanted) subscriptions.remove(added.removeAt(added.lastIndex))
            while (added.size < wanted) {
                val subscription = generatedSubscription(added.size, clock.instant())
                subscriptions[subscription.id] = subscription
                added += subscription.id
            }
        }
    }

    /** Publishes the next story now, for the debug screen; the timer counts from here. */
    fun publishNow() {
        synchronized(lock) {
            publishDue()
            val now = clock.instant()
            publishedAt += now
            nextDue = now.plus(PUBLISH_EVERY)
            all = null
            writeLog()
        }
    }

    private fun publishDue() {
        val now = clock.instant()
        // Never more than one round behind, so a process left asleep does not wake to hundreds of stories.
        var due = maxOf(nextDue ?: now.plus(PUBLISH_EVERY), now.minus(PUBLISH_EVERY.multipliedBy(toPublish.size - 1L)))
        val before = publishedAt.size
        while (!due.isAfter(now)) {
            publishedAt += due
            due = due.plus(PUBLISH_EVERY)
        }
        nextDue = due
        if (publishedAt.size > before) {
            all = null
            writeLog()
        }
    }

    /** The set goes round: after its last story it starts again, under new keys. */
    private fun published(index: Int, at: Instant): FakeStory {
        val story = toPublish[index % toPublish.size]
        val round = index / toPublish.size
        return story.copy(key = if (round == 0) story.key else "${story.key}-r$round", publishedAt = at)
    }

    /** A missing or damaged record reads as far as it can be read. */
    private fun readLog(): List<Instant> =
        try {
            publishedLog?.takeIf { it.isFile }?.readLines().orEmpty()
                .map { it.toLongOrNull() }
                .takeWhile { it != null }
                .map { Instant.ofEpochMilli(it!!) }
        } catch (_: IOException) {
            emptyList()
        }

    private fun writeLog() {
        val log = publishedLog ?: return
        try {
            val next = File(log.path + ".next")
            next.writeText(publishedAt.joinToString("") { "${it.toEpochMilli()}\n" })
            next.renameTo(log)
        } catch (_: IOException) {
            // The server still answers; after a restart it repeats the last few stories.
        }
    }

    private val subscriptions = LinkedHashMap<String, FakeSubscription>()
    private val windows = mutableListOf<FakeWindow>()
    private val devices = LinkedHashMap<String, FakeDevice>()

    init {
        seedSubscriptions()
    }

    /** The attack lab's stories: served by key, listed nowhere. */
    @Volatile
    private var planted: Map<String, FakeStory> = emptyMap()
    private var plantedInWindows: List<FakeStory> = emptyList()
    val repliesLost = java.util.concurrent.atomic.AtomicInteger()

    fun plant(stories: List<PlantedStory>) {
        val base = seeded.first()
        planted =
            stories.associate {
                it.key to
                    base.copy(
                        key = it.key,
                        title = it.title,
                        sourceUrl = it.sourceUrl,
                        summary = it.summary ?: base.summary,
                        actorNames = it.actor?.let(::listOf) ?: base.actorNames,
                    )
            }
        plantedInWindows = stories.filter { it.inWindows }.mapNotNull { planted[it.key] }
    }

    fun story(key: String): FakeStory = planted[key] ?: stories.firstOrNull { it.key == key } ?: notFound("story")

    // ---- subscriptions -------------------------------------------------------------------------------

    fun listSubscriptions(limit: Int, offset: Int): Paged<FakeSubscription> =
        synchronized(lock) {
            paginate(subscriptions.values.filter { !it.deleted }.sortedByDescending { it.createdAt }, limit, offset)
        }

    fun subscription(id: String): FakeSubscription =
        synchronized(lock) { subscriptions[id]?.takeIf { !it.deleted } ?: notFound("subscription") }

    fun createSubscription(body: JsonObject): FakeSubscription =
        synchronized(lock) {
            val name = body.optString("name")?.trim()
            if (name.isNullOrEmpty()) invalid("name is required", "name")
            val filters = parseFilters(body, partial = false)
            if (filters.values.all { it.isEmpty() }) invalid("at least one filter must be set", "filters")
            val timezone = body.optString("timezone") ?: "UTC"
            val zone = parseZone(timezone)
            val cadence = parseCadence(body, cadenceRequired = true)!!
            val now = clock.instant()
            val subscription =
                FakeSubscription(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    filters = filters,
                    cadence = cadence,
                    timezone = timezone,
                    nextFireAt = nextFireAt(cadence, zone, now).truncatedTo(ChronoUnit.SECONDS),
                    isPaused = false,
                    createdAt = now.truncatedTo(ChronoUnit.MILLIS),
                    updatedAt = now.truncatedTo(ChronoUnit.MILLIS),
                )
            subscriptions[subscription.id] = subscription
            subscription
        }

    /** Only keys present in [body] change. An empty list clears a filter; at least one filter must remain. */
    fun patchSubscription(id: String, body: JsonObject): FakeSubscription =
        synchronized(lock) {
            val current = subscription(id)
            val now = clock.instant()
            val newName =
                if ("name" in body) body.optString("name")?.trim()?.takeIf { it.isNotEmpty() } ?: invalid("name must not be empty", "name") else current.name
            val patchedFilters = parseFilters(body, partial = true)
            val filters = current.filters.toMutableMap().apply { putAll(patchedFilters) }
            if (filters.values.all { it.isEmpty() }) invalid("at least one filter must remain", "filters")
            val timezone = if ("timezone" in body) body.optString("timezone") ?: invalid("timezone must not be null", "timezone") else current.timezone
            val zone = parseZone(timezone)
            val cadence = parseCadence(body, cadenceRequired = false) ?: current.cadence
            val paused = if ("is_paused" in body) body.optBoolean("is_paused") ?: invalid("is_paused must be a boolean", "is_paused") else current.isPaused
            val resumed = current.isPaused && !paused
            val recompute = "cadence" in body || timezone != current.timezone || resumed
            val updated =
                current.copy(
                    name = newName,
                    filters = filters,
                    cadence = cadence,
                    timezone = timezone,
                    isPaused = paused,
                    nextFireAt = if (recompute) nextFireAt(cadence, zone, now).truncatedTo(ChronoUnit.SECONDS) else current.nextFireAt,
                    updatedAt = now.truncatedTo(ChronoUnit.MILLIS),
                )
            subscriptions[id] = updated
            updated
        }

    fun deleteSubscription(id: String) =
        synchronized(lock) {
            val current = subscription(id)
            subscriptions[id] = current.copy(deleted = true, updatedAt = clock.instant().truncatedTo(ChronoUnit.MILLIS))
        }

    /** Live preview: every story matching the saved filters now, newest first. */
    fun matches(subscription: FakeSubscription): List<FakeStory> = stories.filter { it.matches(subscription.filters) }

    /** A matched story, which may also be one frozen into a past window (its filters could have changed since). */
    fun matchedStory(subscription: FakeSubscription, key: String): FakeStory {
        val story = story(key)
        val inWindow = synchronized(lock) { windows.any { it.subscriptionId == subscription.id && key in it.storyKeys } }
        if (!story.matches(subscription.filters) && !inWindow) notFound("story")
        return story
    }

    fun window(subscriptionId: String, windowId: String): Pair<FakeWindow, List<FakeStory>> =
        synchronized(lock) {
            val window = windows.firstOrNull { it.id == windowId && it.subscriptionId == subscriptionId } ?: notFound("window")
            window to plantedInWindows + seeded.filter { it.key in window.storyKeys }
        }

    // ---- devices -------------------------------------------------------------------------------------

    /** Upsert by FCM token: registering a known token returns the same record, un-revoked and refreshed. */
    fun registerDevice(body: JsonObject): FakeDevice =
        synchronized(lock) {
            val platform = body.optString("platform")
            if (platform !in setOf("ios", "android", "web")) invalid("platform must be ios, android or web", "platform")
            val token = body.optString("fcm_token")?.takeIf { it.isNotBlank() } ?: invalid("fcm_token is required", "fcm_token")
            val label = body.optString("device_label")
            val now = clock.instant().truncatedTo(ChronoUnit.MILLIS)
            val existing = devices.values.firstOrNull { it.fcmToken == token }
            val device =
                existing?.copy(platform = platform!!, label = label ?: existing.label, updatedAt = now, lastSeenAt = now, revokedAt = null)
                    ?: FakeDevice(UUID.randomUUID().toString(), platform!!, token, label, now, now, now, null)
            devices[device.id] = device
            device
        }

    fun revokeDevice(id: String) =
        synchronized(lock) {
            val device = devices[id] ?: notFound("device")
            devices[id] = device.copy(revokedAt = clock.instant().truncatedTo(ChronoUnit.MILLIS))
        }

    // ---- seeding -------------------------------------------------------------------------------------

    private fun seedSubscriptions() {
        val now = clock.instant()
        fun at(minutesAgo: Long) = now.minusSeconds(minutesAgo * 60).truncatedTo(ChronoUnit.MILLIS)
        val kolkata = "Asia/Kolkata"
        val zone = ZoneId.of(kolkata)
        fun filters(vararg pairs: Pair<String, List<String>>) = FILTER_FIELDS.associateWith { emptyList<String>() } + pairs
        fun put(s: FakeSubscription) {
            subscriptions[s.id] = s.copy(nextFireAt = nextFireAt(s.cadence, zone, now).truncatedTo(ChronoUnit.SECONDS))
        }
        put(
            FakeSubscription(
                FakeSeed.SUBSCRIPTION_ID, "Incident alert", filters("categories" to listOf("incidents_and_breaches")),
                CadenceSpec("realtime"), kolkata, now, false, at(60 * 24 * 7), at(60 * 24 * 7),
            ),
        )
        put(
            FakeSubscription(
                FakeSeed.ALL_SUBSCRIPTION_ID, "All", filters("categories" to SECTIONS.map { it.first }),
                CadenceSpec("hourly", minute = 0), kolkata, now, false, at(60 * 24 * 5), at(60 * 24 * 5),
            ),
        )
        put(
            FakeSubscription(
                FakeSeed.HEALTHCARE_SUBSCRIPTION_ID, "Healthcare ransomware",
                filters(
                    "categories" to listOf("ransomware_activity", "incidents_and_breaches"),
                    "target_sectors" to listOf("Healthcare"),
                ),
                CadenceSpec("weekly", time = LocalTime.of(9, 0), dayOfWeek = 0), kolkata, now, true, at(60 * 24 * 2), at(60 * 24 * 2),
            ),
        )
        // The seed, not [stories]: starting the server is not using it.
        val windowStories = seeded.filter { it.sectionKey == "incidents_and_breaches" && it.publishedAt in windowStart(now)..windowEnd(now) }
        windows +=
            FakeWindow(
                id = FakeSeed.WINDOW_ID,
                subscriptionId = FakeSeed.SUBSCRIPTION_ID,
                startAt = windowStart(now),
                endAt = windowEnd(now),
                sentAt = windowEnd(now).plusSeconds(4),
                storyKeys = windowStories.map { it.key },
            )
    }
}

// ---- body parsing: typed access to a JsonObject with 422s on wrong types ----------------------------------

private fun JsonObject.primitive(name: String): JsonPrimitive? =
    when (val e = this[name]) {
        null, JsonNull -> null
        is JsonPrimitive -> e
        else -> invalid("$name has the wrong type", name)
    }

internal fun JsonObject.optString(name: String): String? =
    primitive(name)?.also { if (!it.isString) invalid("$name must be a string", name) }?.content

internal fun JsonObject.optInt(name: String): Int? {
    val p = primitive(name) ?: return null
    if (p.isString) invalid("$name must be an integer", name)
    return p.content.toIntOrNull() ?: invalid("$name must be an integer", name)
}

internal fun JsonObject.optBoolean(name: String): Boolean? {
    val p = primitive(name) ?: return null
    if (p.isString) invalid("$name must be a boolean", name)
    return p.content.toBooleanStrictOrNull() ?: invalid("$name must be a boolean", name)
}

private fun JsonObject.stringList(name: String): List<String> =
    when (val e = this[name]) {
        null, JsonNull -> emptyList()
        is JsonArray -> e.map { item -> (item as? JsonPrimitive)?.takeIf { it.isString }?.content ?: invalid("$name must be a list of strings", name) }
        else -> invalid("$name must be a list of strings", name)
    }

/** For a PATCH ([partial]) only the keys present are returned; for a create, all nine with absent ones empty. */
private fun parseFilters(body: JsonObject, partial: Boolean): Map<String, List<String>> =
    FILTER_FIELDS.filter { !partial || it in body }.associateWith { body.stringList(it).filter { v -> v.isNotBlank() } }

private fun parseZone(name: String): ZoneId =
    try {
        ZoneId.of(name)
    } catch (_: DateTimeException) {
        invalid("timezone must be an IANA name", "timezone")
    }

private val CADENCE_FIELDS = listOf("cadence_minute", "cadence_time", "cadence_day_of_week", "cadence_day_of_month", "cadence_month")

/** Which cadence fields each cadence requires; every other one must be unset. */
private val REQUIRED_BY_CADENCE: Map<String, Set<String>> =
    mapOf(
        "realtime" to emptySet(),
        "hourly" to setOf("cadence_minute"),
        "daily" to setOf("cadence_time"),
        "weekly" to setOf("cadence_time", "cadence_day_of_week"),
        "monthly" to setOf("cadence_time", "cadence_day_of_month"),
        "yearly" to setOf("cadence_time", "cadence_day_of_month", "cadence_month"),
    )

/**
 * Validates `cadence` + its fields exactly as the API table says. Returns null when [cadenceRequired] is
 * false and the body carries neither `cadence` nor any cadence field (a PATCH that leaves cadence alone).
 * A PATCH with cadence fields but no `cadence` is rejected: cadence must travel with all of its fields.
 */
private fun parseCadence(body: JsonObject, cadenceRequired: Boolean): CadenceSpec? {
    val hasAnyField = CADENCE_FIELDS.any { body[it] != null && body[it] != JsonNull }
    if (!cadenceRequired && "cadence" !in body) {
        if (hasAnyField) invalid("cadence fields must be sent together with cadence", "cadence")
        return null
    }
    val kind = body.optString("cadence") ?: invalid("cadence is required", "cadence")
    val required = REQUIRED_BY_CADENCE[kind] ?: invalid("cadence must be one of ${REQUIRED_BY_CADENCE.keys.joinToString()}", "cadence")
    for (field in CADENCE_FIELDS) {
        val present = body[field] != null && body[field] != JsonNull
        if (field in required && !present) invalid("$field is required for $kind", field)
        if (field !in required && present) invalid("$field must be unset for $kind", field)
    }
    val minute = body.optInt("cadence_minute")?.also { if (it !in 0..59) invalid("cadence_minute must be 0-59", "cadence_minute") }
    val dow = body.optInt("cadence_day_of_week")?.also { if (it !in 0..6) invalid("cadence_day_of_week must be 0-6", "cadence_day_of_week") }
    val dom = body.optInt("cadence_day_of_month")?.also { if (it !in 1..28) invalid("cadence_day_of_month must be 1-28", "cadence_day_of_month") }
    val month = body.optInt("cadence_month")?.also { if (it !in 1..12) invalid("cadence_month must be 1-12", "cadence_month") }
    val time =
        body.optString("cadence_time")?.let {
            try {
                LocalTime.parse(it)
            } catch (_: DateTimeException) {
                invalid("cadence_time must be HH:mm or HH:mm:ss", "cadence_time")
            }
        }
    return CadenceSpec(kind, minute, time, dow, dom, month)
}

internal fun LocalTime.wire(): String = format(TIME_FORMAT)
