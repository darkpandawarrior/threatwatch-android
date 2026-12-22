package io.github.darkpandawarrior.threatwatch.core.security

/**
 * The only custom keys a crash report may carry. A key outside this list is dropped, so a new field such as
 * an email or a story title cannot be added by accident. The list checks keys, not values: callers must pass
 * identifiers and codes (`subscription_id` is a UUID, `last_http_status` a number), never content.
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
