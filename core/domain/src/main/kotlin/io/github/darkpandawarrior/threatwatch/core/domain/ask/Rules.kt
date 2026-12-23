package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.topValues
import io.github.darkpandawarrior.threatwatch.core.domain.insight.valueKey
import io.github.darkpandawarrior.threatwatch.core.domain.insight.valuesOf
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

private val CVE_ID = Regex("(?i)\\bCVE-\\d{4}-\\d{4,7}\\b")
private val TECHNIQUE_ID = Regex("(?i)\\bT\\d{4}(\\.\\d{3})?\\b")
private val WORD = Regex("[\\p{L}\\p{N}]+")

/** Words that shape a sentence and narrow nothing. */
private val NOISE =
    (
        "a an the of on in at to from for with and or against about any all me my show find list give get " +
            "what whats which is are was were there has have been new latest recent news story stories report " +
            "reports attack attacks attacking hit hits hitting target targets targeting targeted sector " +
            "industry country threat threats incident incidents please since by s"
    ).split(" ").toSet()

private val NEGATIONS = setOf("not", "no", "without", "except", "excluding", "non")

/** The longest server name worth looking for, in words. */
private const val NAME_WORDS = 6

private const val MAX_WINDOW = 365L

/** The dates and markings in typed words, and which words they used up. */
internal data class Fixed(
    val published: PublishedRange,
    val tlp: Set<Tlp>,
    val confidence: Set<Confidence>,
    val used: Set<Int>,
)

private fun words(text: String): List<MatchResult> = WORD.findAll(text).toList()

private fun List<MatchResult>.lower(): List<String> = map { it.value.lowercase(Locale.ROOT) }

/** Dates and markings are read by plain code in both engines: a model adds nothing to them. */
internal fun readFixed(
    text: String,
    now: Instant,
    zone: ZoneId,
): Fixed {
    val tokens = words(text).lower()
    val used = mutableSetOf<Int>()
    var published: PublishedRange = PublishedRange.AnyTime
    val tlp = mutableSetOf<Tlp>()
    val confidence = mutableSetOf<Confidence>()
    val today = now.atZone(zone).truncatedTo(ChronoUnit.DAYS)

    fun take(
        from: Int,
        count: Int,
    ) = used.addAll(from until from + count)

    for (i in tokens.indices) {
        if (i in used) continue
        val word = tokens[i]
        val next = tokens.getOrNull(i + 1)
        val count = next?.toLongOrNull()
        val unit = tokens.getOrNull(i + 2)?.removeSuffix("s")
        when {
            word in setOf("last", "past") && count != null && count in 1..MAX_WINDOW &&
                unit in setOf("hour", "day", "week", "month") -> {
                published =
                    PublishedRange.Within(
                        when (unit) {
                            "hour" -> Duration.ofHours(count)
                            "day" -> Duration.ofDays(count)
                            "week" -> Duration.ofDays(count * 7)
                            else -> Duration.ofDays(count * 30)
                        },
                    )
                take(i, 3)
            }
            word in setOf("this", "last", "past") && next in setOf("week", "month", "year") -> {
                val days = if (next == "week") 7L else if (next == "month") 30L else MAX_WINDOW
                published = PublishedRange.Within(Duration.ofDays(days))
                take(i, 2)
            }
            word == "today" -> {
                published = PublishedRange.Between(from = today.toInstant())
                take(i, 1)
            }
            word == "yesterday" -> {
                published = PublishedRange.Between(today.minusDays(1).toInstant(), today.toInstant().minusMillis(1))
                take(i, 1)
            }
            word == "tlp" && next != null -> {
                val strict = next == "amber" && tokens.getOrNull(i + 2) == "strict"
                val marking = if (strict) Tlp.AmberStrict else Tlp.parse(next)
                if (marking != Tlp.Unknown) {
                    tlp += marking
                    take(i, if (strict) 3 else 2)
                }
            }
            next == "confidence" -> {
                Confidence.entries.firstOrNull { it.wireName.equals(word, ignoreCase = true) }?.let {
                    confidence += it
                    take(i, 2)
                }
            }
        }
    }
    return Fixed(published, tlp, confidence, used)
}

/** Puts names into a query: one section is the feed's section, several are the categories filter. */
internal fun queryOf(
    names: List<KnownName>,
    ransomware: Boolean?,
    cves: List<String>,
    fixed: Fixed,
    text: String,
): FeedQuery {
    val sections = names.filterIsInstance<KnownName.OfSection>().map { it.key }.distinct()
    var entities = SubscriptionFilters()
    names.filterIsInstance<KnownName.OfField>().groupBy { it.field }.forEach { (field, found) ->
        entities = entities.with(field, found.map { it.value }.distinct())
    }
    if (sections.size > 1) entities = entities.with(FilterField.Categories, sections)
    return FeedQuery(
        sectionKey = sections.singleOrNull(),
        text = text,
        filters =
            FeedFilters(
                ransomware = ransomware,
                tlp = fixed.tlp,
                confidence = fixed.confidence,
                published = fixed.published,
                entities = entities,
                cves = cves.map { it.uppercase(Locale.ROOT) }.distinct(),
            ),
    )
}

/**
 * Words to a query by plain code. Known names, dates and ids become filters. The longest run of words nothing knows
 * becomes the text search, which the server matches as one phrase, and the other runs are listed as dropped.
 */
fun understandByRules(
    typed: String,
    vocabulary: Vocabulary,
    now: Instant,
    zone: ZoneId,
): Understood {
    val index = NameIndex(vocabulary)
    val names = mutableListOf<KnownName>()
    val dropped = mutableListOf<String>()
    val cves = CVE_ID.findAll(typed).map { it.value }.toList()
    var rest = CVE_ID.replace(typed, " , ")
    TECHNIQUE_ID.findAll(rest).forEach { id ->
        index.find(id.value)?.let(names::add) ?: dropped.add(id.value)
    }
    rest = TECHNIQUE_ID.replace(rest, " , ")

    val tokens = words(rest)
    val lower = tokens.lower()
    val fixed = readFixed(rest, now, zone)
    val used = fixed.used.toMutableSet()
    var ransomware: Boolean? = null
    var negated = false

    fun phrase(
        from: Int,
        to: Int,
    ) = rest.substring(tokens[from].range.first, tokens[to].range.last + 1)

    var i = 0
    while (i < tokens.size) {
        if (i in used) {
            i++
            continue
        }
        if (lower[i] in NEGATIONS) {
            negated = true
            used += i++
            continue
        }
        val length =
            (minOf(NAME_WORDS, tokens.size - i) downTo 1).firstOrNull { length ->
                (i until i + length).none { it in used } && index.find(phrase(i, i + length - 1)) != null
            }
        val isRansomware = lower[i] == "ransomware" || lower[i] == "ransom"
        when {
            // A section whose name starts with "ransomware" wins over the flag only when typed in full.
            length != null && !(isRansomware && length == 1) -> {
                val found = phrase(i, i + length - 1)
                // The server cannot be asked to leave a name out.
                if (negated) dropped += "not $found" else names += checkNotNull(index.find(found))
                used.addAll(i until i + length)
                negated = false
                i += length
            }
            isRansomware -> {
                ransomware = !negated
                negated = false
                used += i++
            }
            negated && lower[i] !in NOISE -> {
                dropped += "not ${tokens[i].value}"
                negated = false
                used += i++
            }
            else -> i++
        }
    }

    val runs = mutableListOf<MutableList<Int>>()
    tokens.indices.filter { it !in used && lower[it] !in NOISE }.forEach { at ->
        val run = runs.lastOrNull()
        if (run != null && run.last() == at - 1) run += at else runs += mutableListOf(at)
    }
    val unknown = runs.map { phrase(it.first(), it.last()) }
    val search = unknown.maxByOrNull { it.length }.orEmpty()
    dropped += unknown - search

    return Understood(queryOf(names, ransomware, cves, fixed, search), dropped.distinct(), AskSource.Rules)
}

private const val SHARED = 2

/**
 * A counted brief of [stories], newest first. The caller has already left out the restricted ones. [total] is how
 * many were asked about, when more than were read.
 */
fun briefByRules(
    stories: List<Story>,
    total: Int = stories.size,
): Brief {
    if (stories.isEmpty()) return Brief(emptyList(), removed = 0, source = AskSource.Rules)
    val keys = stories.map { it.activityKey }
    val ransomware = stories.count { it.isRansomware }
    // Only some of a long or partly restricted set is read, and then no count of them is given as a count of all.
    val all = total == stories.size
    val of = if (all) "of them" else "of the ${stories.size} read"
    val opening =
        when {
            !all -> "$total new stories."
            stories.size == 1 -> "1 new story: ${stories.single().title}"
            ransomware == 0 -> "${stories.size} new stories."
            else -> "${stories.size} new stories, $ransomware of them about ransomware."
        }

    fun shared(
        field: EntityField,
        sentence: (String, Int) -> String,
    ): BriefLine? {
        val top = topValues(stories, field).firstOrNull()?.takeIf { it.stories >= SHARED } ?: return null
        val named = stories.filter { story -> story.valuesOf(field).any { valueKey(it) == valueKey(top.name) } }
        return BriefLine(sentence(top.name, top.stories), named.map { it.activityKey })
    }

    val who =
        shared(EntityField.Actor) { name, count -> "$name is named in $count $of." }
            ?: shared(EntityField.Malware) { name, count -> "$name appears in $count $of." }
    val what =
        shared(EntityField.Cve) { name, count -> "$name is in $count $of." }
            ?: shared(EntityField.Sector) { name, count -> "$name is the most named target sector, in $count${if (all) "" else " $of"}." }
            ?: shared(EntityField.Country) { name, count -> "$name is the most named target country, in $count${if (all) "" else " $of"}." }
    return Brief(listOfNotNull(BriefLine(opening, keys), who, what), removed = 0, source = AskSource.Rules)
}
