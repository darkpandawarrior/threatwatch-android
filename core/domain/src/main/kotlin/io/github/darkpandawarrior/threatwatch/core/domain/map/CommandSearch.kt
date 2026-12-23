package io.github.darkpandawarrior.threatwatch.core.domain.map

import java.util.Locale

private const val STARTS = 0
private const val WORD_STARTS = 1
private const val CONTAINS = 2

/**
 * The [items] that hold every word typed, best first: text that starts with what was typed, then text with a word
 * that starts with the first word typed, then the rest. Equals keep the order they came in. A blank query keeps
 * everything.
 */
fun <T> searchCommands(
    items: List<T>,
    query: String,
    text: (T) -> String,
): List<T> {
    val typed = query.trim().lowercase(Locale.ROOT)
    if (typed.isEmpty()) return items
    val words = typed.split(' ').filter { it.isNotEmpty() }
    return items
        .mapNotNull { item ->
            val held = text(item).lowercase(Locale.ROOT)
            if (words.any { it !in held }) return@mapNotNull null
            val rank =
                when {
                    held.startsWith(typed) -> STARTS
                    held.split(' ').any { it.startsWith(words.first()) } -> WORD_STARTS
                    else -> CONTAINS
                }
            rank to item
        }.sortedBy { it.first }
        .map { it.second }
}

private val CVE_ID = Regex("CVE-\\d{4}-\\d{4,}", RegexOption.IGNORE_CASE)

/** [query] as a CVE id when it is a whole one, so it can be opened even if no loaded story names it. */
fun cveIn(query: String): String? = query.trim().takeIf { CVE_ID.matches(it) }?.uppercase(Locale.ROOT)
