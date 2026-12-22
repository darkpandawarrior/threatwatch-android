package io.github.darkpandawarrior.threatwatch.feature.debug

import android.content.Context
import android.content.Intent
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest
import io.github.darkpandawarrior.threatwatch.core.network.RequestLogFormat

/** A share intent carries its text through Binder, which fails near 1 MB; this stays well under it. */
private const val MAX_EXPORT_CHARS = 100_000

/**
 * The log as text, newest first. Entries were redacted when they were recorded, and hold headers and bodies only
 * in debuggable builds. Whole requests are dropped from the old end to stay under [maxChars].
 */
internal fun exportText(
    entries: List<LoggedRequest>,
    maxChars: Int = MAX_EXPORT_CHARS,
): String {
    val out = StringBuilder()
    for ((index, entry) in entries.withIndex()) {
        val block =
            buildString {
                appendLine("${entry.status ?: entry.failure ?: "failed"} in ${entry.durationMs} ms")
                appendLine(RequestLogFormat.curl(entry))
                entry.responseBody?.takeIf { it.isNotEmpty() }?.let { appendLine("response: $it") }
                appendLine()
            }
        if (out.length + block.length > maxChars) {
            out.append("(${entries.size - index} older requests left out)")
            break
        }
        out.append(block)
    }
    return out.toString().trimEnd()
}

internal fun shareText(
    context: Context,
    title: String,
    text: String,
) {
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, title))
}
