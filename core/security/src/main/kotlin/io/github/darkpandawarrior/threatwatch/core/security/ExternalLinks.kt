package io.github.darkpandawarrior.threatwatch.core.security

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import java.net.URI
import java.net.URISyntaxException

/**
 * The single gate for opening a link from content (a story's `source_url` comes from the backend, which
 * relays third-party reporting). Rules: HTTPS only, a real host, no embedded credentials, no whitespace or
 * control characters, bounded length. So `javascript:`, `file:`, `content:`, `intent:`, `http:` and
 * `https://trusted.example@evil.example/` are all refused. Links open in a Custom Tab (the user's
 * browser, with its own sandbox and address bar), never in a WebView inside this app.
 */
object ExternalLinks {
    private const val MAX_LENGTH = 2048

    /** [raw] when it is safe to open, else `null`. Pure Kotlin, so it is unit-tested on the JVM. */
    fun sanitize(raw: String?): String? {
        if (raw.isNullOrEmpty() || raw.length > MAX_LENGTH) return null
        if (raw.any { it.isWhitespace() || it.isISOControl() }) return null
        val uri =
            try {
                URI(raw)
            } catch (_: URISyntaxException) {
                return null
            }
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        if (uri.rawUserInfo != null) return null
        if (uri.host.isNullOrBlank()) return null
        return raw
    }

    /** `true` if a browser was launched; `false` if the link was refused or nothing can open it. */
    fun open(
        context: Context,
        raw: String?,
    ): Boolean {
        val safe = sanitize(raw) ?: return false
        val tab = CustomTabsIntent.Builder().build()
        if (context !is Activity) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            tab.launchUrl(context, Uri.parse(safe))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
