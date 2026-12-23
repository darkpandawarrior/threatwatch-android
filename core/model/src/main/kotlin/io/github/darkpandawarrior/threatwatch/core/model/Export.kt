package io.github.darkpandawarrior.threatwatch.core.model

import java.io.OutputStream

enum class ExportFormat(
    val mimeType: String,
    /** What follows the date in the suggested file name. */
    val fileSuffix: String,
) {
    Csv("text/csv", ".csv"),
    Stix("application/json", "-stix.json"),
}

/** The file the reader chose. */
interface ExportSink {
    fun open(): OutputStream?

    /** True only when the file is known to hold nothing. */
    fun isEmpty(): Boolean

    /** False when the file could not be removed. */
    fun delete(): Boolean
}

/** What an export holds and what it left out, counted in stories. */
data class ExportSummary(
    /** Stories that will be written. */
    val included: Int,
    /** Of those, how many are marked TLP:AMBER. */
    val amber: Int = 0,
    /** Of those, how many are marked TLP:AMBER+STRICT. */
    val amberStrict: Int = 0,
    /** Left out for being TLP:RED. */
    val red: Int = 0,
    /** Left out for a marking that could not be read. */
    val unmarked: Int = 0,
    /** Left out because the full story, which holds the marking, could not be read. */
    val unread: Int = 0,
    /** Stories on the screen's list. */
    val loaded: Int = included,
    /** Stories the server says there are; more than [loaded] when the list is partial. */
    val total: Int = loaded,
)

sealed interface ExportState {
    data class Reading(
        val done: Int,
        val total: Int,
    ) : ExportState

    data class Ready(
        val summary: ExportSummary,
        val failure: ExportFailure? = null,
    ) : ExportState

    data class Saving(val summary: ExportSummary) : ExportState

    data class Saved(val count: Int) : ExportState

    /** A place was chosen after the stories to write were gone. Nothing was written. */
    data class Lost(val file: ExportFailure) : ExportState
}

/**
 * What became of the chosen file when nothing was saved in it: an unfinished or empty file was removed, or could
 * not be, or a file that may be the reader's own was not touched.
 */
enum class ExportFailure { FileRemoved, FileLeft, FileKept }
