package io.github.darkpandawarrior.threatwatch.core.data

/**
 * The marks, embeddings, overrides and isolates of Unicode's bidirectional text. Server and push text is written by whoever
 * wrote the report, and one of these makes it read on screen in another order than it was written, so that a file name
 * ending in ".exe" looks as if it ends in ".jpg". Right to left scripts do not need them to read correctly.
 */
private val REORDERING = Regex("[\\u061C\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]")

internal fun String.inReadingOrder(): String = replace(REORDERING, "")

internal fun List<String>.inReadingOrder(): List<String> = map { it.inReadingOrder() }
