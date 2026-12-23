package io.github.darkpandawarrior.threatwatch.core.security.export

import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/*
 * A STIX 2.1 bundle (OASIS Standard, https://docs.oasis-open.org/cti/stix/v2.1/os/stix-v2.1-os.html): one report
 * per story and one object per name the story carries. No relationships, because the API states none.
 *
 * Ids are UUIDv5 under this app's own namespace (section 2.9 allows it and forbids the observable namespace). A
 * report or name id is made from everything the object holds, its marking and spelling included: section 3.6 lets
 * one id and `modified` stand for one content only, and the API does not say when a story changed. So an object
 * keeps its id for as long as it is written the same way, and one that differs is a new object, not a version.
 * Name objects get one fixed timestamp so their bytes repeat; a report is dated by its story.
 *
 * TLP: the marking definitions of section 7.2.1.4, which are TLP 1.0, so CLEAR is written as white. TLP 1.0 has
 * no AMBER+STRICT: such a story gets TLP:AMBER, which every reader knows, and also the AMBER+STRICT marking of
 * the OASIS TLP 2.0 extension.
 */

private val NAMESPACE: UUID = UUID.fromString("1540a99e-b79f-4c32-acd0-e8d6e03b4271")
private const val NAMES_DATED = "2026-01-01T00:00:00.000Z"
private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
private val TECHNIQUE = Regex("T\\d{4}(\\.\\d{3})?")
private val CVE = Regex("CVE-\\d{4}-\\d{4,}", RegexOption.IGNORE_CASE)
private const val TLP_2_EXTENSION = "extension-definition--60a3c5c5-0d10-413e-aab3-9e08dde9e88d"

private class Marking(
    val id: String,
    val json: JsonObject,
)

private fun tlp1(
    uuid: String,
    level: String,
) = "marking-definition--$uuid".let { id ->
    Marking(
        id,
        stixObject("marking-definition", id) {
            put("created", "2017-01-20T00:00:00.000Z")
            put("definition_type", "tlp")
            put("name", "TLP:${level.uppercase()}")
            putJsonObject("definition") { put("tlp", level) }
        },
    )
}

private val WHITE = tlp1("613f2e26-407d-48c7-9eca-b8e91df99dc9", "white")
private val GREEN = tlp1("34098fce-860f-48ae-8e50-ebd3cc5e41da", "green")
private val AMBER = tlp1("f88d31f6-486f-44da-b317-01333bde0b82", "amber")
private val AMBER_STRICT =
    "marking-definition--939a9414-2ddd-4d32-a0cd-375ea402b003".let { id ->
        Marking(
            id,
            stixObject("marking-definition", id) {
                put("created", "2022-10-01T00:00:00.000Z")
                put("name", "TLP:AMBER+STRICT")
                putJsonObject("extensions") {
                    putJsonObject(TLP_2_EXTENSION) {
                        put("extension_type", "property-extension")
                        put("tlp_2_0", "amber+strict")
                    }
                }
            },
        )
    }

/** Ordered from the least restrictive: a name shared by two reports takes the later of their markings. */
private fun markingsFor(rank: Int): List<Marking> =
    when (rank) {
        0 -> listOf(WHITE)
        1 -> listOf(GREEN)
        2 -> listOf(AMBER)
        else -> listOf(AMBER, AMBER_STRICT)
    }

private fun rank(tlp: Tlp): Int =
    when (tlp) {
        Tlp.Clear -> 0
        Tlp.Green -> 1
        Tlp.Amber -> 2
        else -> 3
    }

private class Name(
    val type: String,
    val name: String,
    var rank: Int,
)

/** Blocked stories are dropped here too, so no caller can write one by mistake. */
fun stixBundleOf(stories: List<Story>): String {
    val allowed = stories.filter { tlpSharing(it.tlp) != TlpSharing.Blocked }.distinctBy { it.activityKey }
    if (allowed.isEmpty()) return Json.encodeToString(JsonObject.serializer(), bundle(emptyList()))

    val producer = stixId("identity", "threatwatch")
    val names = LinkedHashMap<String, Name>()
    val refs =
        allowed.map { story ->
            story
                .names()
                .map { (type, name) ->
                    val key = "$type:${name.lowercase()}"
                    val known = names.getOrPut(key) { Name(type, name, rank(story.tlp)) }
                    known.rank = maxOf(known.rank, rank(story.tlp))
                    key
                }.distinct()
        }

    val identity =
        stixObject("identity", producer) {
            put("created", NAMES_DATED)
            put("modified", NAMES_DATED)
            put("name", "ThreatWatch")
            put("identity_class", "system")
        }
    val markings = allowed.flatMap { markingsFor(rank(it.tlp)) }.distinctBy { it.id }.sortedBy { it.id }
    // Names first: a name's marking, and so its id, is known only after every story has been seen.
    val objects = names.mapValues { (_, name) -> nameObject(name, producer) }
    val reports =
        allowed.zip(refs) { story, keys ->
            val named = keys.map { objects.getValue(it).getValue("id").jsonPrimitive.content }
            report(story, named.ifEmpty { listOf(producer) }, producer)
        }
    return Json.encodeToString(JsonObject.serializer(), bundle(listOf(identity) + markings.map { it.json } + objects.values + reports))
}

private fun bundle(objects: List<JsonObject>) =
    buildJsonObject {
        put("type", "bundle")
        put("id", stixId("bundle", objects.joinToString("\n") { it.toString() }))
        // A list in STIX is never empty: with nothing to hold, the property is left out.
        if (objects.isNotEmpty()) put("objects", JsonArray(objects))
    }

private fun Story.names(): List<Pair<String, String>> =
    listOf(
        "intrusion-set" to actorNames,
        "malware" to malware,
        "tool" to tools,
        "attack-pattern" to techniques,
        "vulnerability" to cves,
    ).flatMap { (type, all) -> all.map { it.trim() }.filter { it.isNotEmpty() }.map { type to it } }

private fun nameObject(
    name: Name,
    producer: String,
) = contentObject(name.type) {
    put("created_by_ref", producer)
    put("created", NAMES_DATED)
    put("modified", NAMES_DATED)
    put("name", name.name)
    // Required by the specification. The API names kinds of malware, not single samples.
    if (name.type == "malware") put("is_family", true)
    if (name.type == "vulnerability" && CVE.matches(name.name)) {
        reference { put("source_name", "cve"); put("external_id", name.name.uppercase()) }
    }
    if (name.type == "attack-pattern" && TECHNIQUE.matches(name.name)) {
        reference {
            put("source_name", "mitre-attack")
            put("external_id", name.name)
            put("url", "https://attack.mitre.org/techniques/${name.name.replace('.', '/')}/")
        }
    }
    marked(name.rank)
}

private fun report(
    story: Story,
    refs: List<String>,
    producer: String,
) = contentObject("report") {
    val published = stamp(story.publishedAt)
    put("created_by_ref", producer)
    put("created", published)
    put("modified", published)
    put("name", story.title)
    val description = story.summary.ifBlank { story.atAGlance }
    if (description.isNotBlank()) put("description", description)
    putJsonArray("report_types") { add(JsonPrimitive("threat-report")) }
    put("published", published)
    putJsonArray("object_refs") { refs.forEach { add(JsonPrimitive(it)) } }
    if (story.isRansomware) putJsonArray("labels") { add(JsonPrimitive("ransomware")) }
    putJsonArray("external_references") {
        addJsonObject {
            put("source_name", "threatwatch")
            put("external_id", story.activityKey)
        }
        ExternalLinks.sanitize(story.sourceUrl)?.let { url ->
            addJsonObject {
                put("source_name", story.source.ifBlank { "source" })
                put("url", url)
            }
        }
    }
    marked(rank(story.tlp))
}

private fun JsonObjectBuilder.reference(fill: JsonObjectBuilder.() -> Unit) {
    putJsonArray("external_references") { addJsonObject(fill) }
}

private fun JsonObjectBuilder.marked(rank: Int) {
    putJsonArray("object_marking_refs") { markingsFor(rank).forEach { add(JsonPrimitive(it.id)) } }
}

private fun stixObject(
    type: String,
    id: String,
    fill: JsonObjectBuilder.() -> Unit,
) = buildJsonObject {
    put("type", type)
    put("spec_version", "2.1")
    put("id", id)
    fill()
}

/** An object whose id is made from all it holds. */
private fun contentObject(
    type: String,
    fill: JsonObjectBuilder.() -> Unit,
): JsonObject {
    val body = buildJsonObject(fill)
    return stixObject(type, stixId(type, body.toString())) { body.forEach { (key, value) -> put(key, value) } }
}

private fun stamp(at: Instant): String = STAMP.format(at)

internal fun stixId(
    type: String,
    name: String,
) = "$type--${uuid5(NAMESPACE, "$type:$name")}"

/** RFC 4122 version 5: SHA-1 of the namespace bytes and the name. The JDK only offers version 3. */
internal fun uuid5(
    namespace: UUID,
    name: String,
): UUID {
    val sha = MessageDigest.getInstance("SHA-1")
    sha.update(ByteBuffer.allocate(16).putLong(namespace.mostSignificantBits).putLong(namespace.leastSignificantBits).array())
    val hash = ByteBuffer.wrap(sha.digest(name.toByteArray()))
    val high = (hash.long and 0xF000L.inv()) or 0x5000L
    val low = (hash.long and 0x3FFFFFFFFFFFFFFFL) or Long.MIN_VALUE
    return UUID(high, low)
}
