package io.github.darkpandawarrior.threatwatch.core.security

import android.os.Bundle

/**
 * Where a push notification points: one window of one subscription. This is the ONLY place push or
 * deep-link extras are read. Extras arrive from outside the process (the FCM payload, or any app that can
 * fire an intent at an exported component), so they are untrusted input: both ids must be canonical
 * UUIDs, and anything else (a path-traversal string, an SQL fragment, a 10 MB blob, a missing key)
 * yields `null` and the caller opens nothing.
 *
 * `UUID.fromString` is deliberately not used: it accepts malformed values such as `1-1-1-1-1`.
 */
data class PushTarget(
    val windowId: String,
    val subscriptionId: String,
) {
    companion object {
        const val KEY_WINDOW_ID = "window_id"
        const val KEY_SUBSCRIPTION_ID = "subscription_id"

        private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        /** Ids are normalised to lower case so the same window never has two spellings. */
        fun parse(extras: Map<String, String?>?): PushTarget? {
            val window = extras?.get(KEY_WINDOW_ID)?.takeIf(UUID_REGEX::matches) ?: return null
            val subscription = extras[KEY_SUBSCRIPTION_ID]?.takeIf(UUID_REGEX::matches) ?: return null
            return PushTarget(window.lowercase(), subscription.lowercase())
        }

        /** Reads only the two known keys, and only as strings (a wrongly typed value reads as absent). */
        fun parse(extras: Bundle?): PushTarget? =
            extras?.let { parse(mapOf(KEY_WINDOW_ID to it.getString(KEY_WINDOW_ID), KEY_SUBSCRIPTION_ID to it.getString(KEY_SUBSCRIPTION_ID))) }
    }
}
