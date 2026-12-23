package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.valuesOf
import io.github.darkpandawarrior.threatwatch.core.model.Story
import java.util.Locale

private val IDS = Regex("(?i)\\b(CVE-\\d{4}-\\d{4,7}|T\\d{4}(\\.\\d{3})?)\\b")

/** A number with what is joined to it, so that a date or the tail of an id is one number and no part of it a count. */
private val NUMBER = Regex("\\d+([.\\-/]\\d+)*")

/** A web address, written plainly or with its dots bracketed. ponytail: "Node.js" reads as one too, and is dropped. */
private val LINK =
    Regex(
        "(?i)://|www\\.|\\[(\\.|dot)]|\\(\\.\\)|[\\p{L}\\p{N}-]\\.\\p{L}{2,}(?![\\p{L}\\p{N}])|\\b\\d{1,3}(\\.\\d{1,3}){3}\\b",
    )

/** Shorter words are mostly grammar and are not counted as words of a story. */
private const val COUNTED_WORD = 4
private val THOUSANDS = Regex("(?<=\\d),(?=\\d{3})")

/** "one" is left out: it is mostly not a count. */
private val NUMBER_WORDS =
    (
        "zero two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen " +
            "seventeen eighteen nineteen twenty thirty forty fifty sixty seventy eighty ninety hundred " +
            "thousand million billion dozen"
    ).split(" ")

private val SECTOR_WORDS =
    (
        "healthcare hospital finance financial bank government manufacturing energy education school university " +
            "telecom telecommunications retail transportation airline technology insurance logistics utility"
    ).split(" ")

private val COUNTRIES: List<String> = Locale.getISOCountries().map { Locale("", it).getDisplayCountry(Locale.ENGLISH) }

/** Words that only hold a sentence together. */
private val GRAMMAR_WORDS =
    (
        "a an and the this that these those it its they their there in on at of for to from by with as also " +
            "meanwhile separately new several multiple some many other another both all more after before during " +
            "while however is are was were has have had one be been being will would could should can may but who " +
            "how why when where which what into over under about than then such each only most same very just now " +
            "per via yet own any few out our"
    ).split(" ").toSet()

/** Words that may start or carry a sentence with a capital letter without being a name. */
private val PLAIN_WORDS =
    GRAMMAR_WORDS +
        (
            "researchers attackers criminals police authorities officials investigators users customers " +
                "organisations organizations companies firms vendors actors ransomware malware phishing data " +
                "security services systems victims no new"
        ).split(" ")

/** A sentence that denies something says the opposite of the same words without one of these. */
private val NEGATIONS = "no not never none nor neither nobody nothing nowhere without cannot".split(" ").toSet()

/** A shorter word may come from a story the sentence does not cite: it is grammar more often than a claim. */
private const val TRACED_WORD = 3

/** A word with its inner hyphens, dots and apostrophes: "CVE-2026-1", "evil.example", "Cl0p". */
private val TOKEN = Regex("[\\p{L}\\p{N}]+([.\\-_'’/][\\p{L}\\p{N}]+)*")

/** Whole-word, any case, with a plural or possessive ending allowed. A number is not found inside a longer one. */
private fun occurs(
    term: String,
    text: String,
): Boolean =
    Regex(
        "(?<![\\p{L}\\p{N}])(?<!\\d[.\\-/])${Regex.escape(term)}(?:s|es|'s|’s)?(?![\\p{L}\\p{N}])(?![.\\-/]\\d)",
        RegexOption.IGNORE_CASE,
    ).containsMatchIn(text)

/** Everything of a story a sentence may take a name or a number from. */
private fun Story.checkedText(): String =
    (
        listOfNotNull(title, atAGlance, summary, analystObservation, howTheAttackWorks) +
            EntityField.entries.flatMap { valuesOf(it) }
    ).joinToString(" | ").replace(THOUSANDS, "")

/** Every name the stories and the server know, to be looked for in a sentence. */
internal fun knownNames(
    vocabulary: Vocabulary,
    stories: List<Story>,
): Set<String> =
    buildSet {
        vocabulary.options.forEach { (_, options) -> options.forEach { add(it.label) } }
        stories.forEach { story -> EntityField.entries.forEach { addAll(story.valuesOf(it)) } }
        addAll(COUNTRIES)
        addAll(SECTOR_WORDS)
    }.filterTo(mutableSetOf()) { it.length > 1 }

/**
 * True when every id, number, known name, capitalised word and negation of [sentence] is written in one of the [cited]
 * stories, at least half of its longer words are too, none of its other words was taken from an [uncited] story the
 * model also read, and it holds no link or hidden character. This shows where the words came from, not that the
 * sentence is true.
 */
internal fun grounded(
    sentence: String,
    cited: List<Story>,
    known: Set<String>,
    uncited: List<Story> = emptyList(),
): Boolean {
    if (cited.isEmpty()) return false
    if (LINK.containsMatchIn(sentence)) return false
    if (sentence.any { it.category == CharCategory.FORMAT || it.category == CharCategory.CONTROL }) return false
    val source = cited.joinToString(" | ") { it.checkedText() }
    val said = sentence.replace(THOUSANDS, "")
    if (IDS.findAll(said).any { !occurs(it.value, source) }) return false
    val rest = IDS.replace(said, " ")
    val numbers = NUMBER.findAll(rest).map { it.value } + NUMBER_WORDS.asSequence().filter { occurs(it, rest) }
    if (numbers.any { !occurs(it, source) }) return false
    if (known.any { occurs(it, rest) && !occurs(it, source) }) return false
    val words = TOKEN.findAll(rest).map { it.value.removeSuffix("'s").removeSuffix("’s") }.toList()
    // Without this a sentence with no name or number would pass under any story it cared to cite.
    val counted = words.filter { it.length >= COUNTED_WORD && it.lowercase(Locale.ROOT) !in PLAIN_WORDS }
    if (counted.count { occurs(it, source) } * 2 < counted.size) return false
    val missing = words.map { it.lowercase(Locale.ROOT) }.filterNot { occurs(it, source) }
    if (missing.any { it in NEGATIONS || it.endsWith("n't") || it.endsWith("n’t") }) return false
    // Words an injected story supplies for a claim it wants credited to another story.
    val elsewhere = uncited.joinToString(" | ") { it.checkedText() }
    if (missing.any { it.length >= TRACED_WORD && it !in GRAMMAR_WORDS && occurs(it, elsewhere) }) return false
    return words.all { word ->
        val name = word.any { it.isUpperCase() || it.isDigit() } || '.' in word
        !name || word.lowercase(Locale.ROOT) in PLAIN_WORDS || word.all { it in '0'..'9' } || occurs(word, source)
    }
}
