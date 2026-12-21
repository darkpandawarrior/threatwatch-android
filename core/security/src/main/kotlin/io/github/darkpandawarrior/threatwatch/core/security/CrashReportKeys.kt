package io.github.darkpandawarrior.threatwatch.core.security

/**
 * The only custom keys a crash report may carry. A key outside this list is dropped, so a future caller
 * cannot put an email, a token or a story title into Crashlytics by accident. Values are identifiers and
 * codes, never content: `subscription_id` is a UUID, `last_http_status` a number.
 */
object CrashReportKeys {
    const val BACKEND = "backend"
    const val SCREEN = "screen"
    const val SUBSCRIPTION_ID = "subscription_id"
    const val LAST_HTTP_STATUS = "last_http_status"

    val allowed: Set<String> = setOf(BACKEND, SCREEN, SUBSCRIPTION_ID, LAST_HTTP_STATUS)

    /** [keys] without anything off the allow list. */
    fun <V> filter(keys: Map<String, V>): Map<String, V> = keys.filterKeys { it in allowed }
}
