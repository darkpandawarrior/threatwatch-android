package io.github.darkpandawarrior.threatwatch.core.security.export

import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing

private val columns: List<Pair<String, (Story) -> String>> =
    listOf(
        "tlp" to { it.tlp.marking() },
        "published" to { it.publishedAt.toString() },
        "title" to { it.title },
        "summary" to { it.summary.ifBlank { it.atAGlance } },
        "section" to { it.sectionLabel },
        "source" to { it.source },
        "source_url" to { ExternalLinks.sanitize(it.sourceUrl).orEmpty() },
        "actors" to { it.actorNames.cell() },
        "malware" to { it.malware.cell() },
        "tools" to { it.tools.cell() },
        "techniques" to { it.techniques.cell() },
        "cves" to { it.cves.cell() },
        "vendors" to { it.vendors.cell() },
        "products" to { it.products.cell() },
        "target_sectors" to { it.targetSectors.cell() },
        "target_countries" to { it.targetCountries.cell() },
        "ransomware" to { it.isRansomware.toString() },
        "id" to { it.activityKey },
    )

/** RFC 4180: every field quoted, quotes doubled, CRLF after every record. Blocked stories are dropped. */
fun csvOf(stories: List<Story>): String {
    val rows =
        stories
            .filter { tlpSharing(it.tlp) != TlpSharing.Blocked }
            .map { story -> columns.map { (_, value) -> value(story) } }
    return (listOf(columns.map { it.first }) + rows).joinToString("") { row -> row.joinToString(",", postfix = "\r\n", transform = ::csvField) }
}

/**
 * One quoted field. The text comes from the internet and a spreadsheet runs a cell that starts like a formula,
 * so such a cell is given a leading apostrophe, which makes it text. A spreadsheet whose list separator is not
 * the comma does not keep the quoted field whole, so a cell it would start inside the field gets one too.
 */
internal fun csvField(value: String): String {
    val whole = if (value.firstOrNull() in FORMULA_STARTS) "'$value" else value
    val safe = whole.replace(FORMULA_AFTER_A_BREAK, "$1'")
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

/** The full width forms are read as formulas too by some spreadsheets. */
private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r', '\n', '\uFF1D', '\uFF0B', '\uFF0D', '\uFF20')

/** A semicolon, tab or line end with a formula start after it, past any spaces and quotes. */
private val FORMULA_AFTER_A_BREAK = Regex("([;\\t\\r\\n])(?=[ \"]*[=+\\-@\\uFF1D\\uFF0B\\uFF0D\\uFF20])")

private fun List<String>.cell() = joinToString("; ")

internal fun Tlp.marking(): String =
    when (this) {
        Tlp.Clear -> "TLP:CLEAR"
        Tlp.Green -> "TLP:GREEN"
        Tlp.Amber -> "TLP:AMBER"
        Tlp.AmberStrict -> "TLP:AMBER+STRICT"
        Tlp.Red -> "TLP:RED"
        Tlp.Unknown -> "TLP:UNKNOWN"
    }
