package io.github.darkpandawarrior.threatwatch.feature.debug

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest

/** A share intent carries its text through Binder, which fails near 1 MB; this stays well under it. */
private const val MAX_EXPORT_CHARS = 100_000

/**
 * The log as text to share, newest first: status, timing, method, path and the redacted headers (where the log
 * keeps detail). No body and no query: a response can be a restricted report, which does not leave the app this way.
 * Whole requests are dropped from the old end to stay under [maxChars].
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
                appendLine("${entry.method} ${Uri.parse(entry.url).encodedPath.orEmpty()}")
                entry.headers.forEach { (name, value) -> appendLine("$name: $value") }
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
