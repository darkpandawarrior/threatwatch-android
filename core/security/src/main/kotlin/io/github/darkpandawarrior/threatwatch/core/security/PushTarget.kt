package io.github.darkpandawarrior.threatwatch.core.security

import android.os.Bundle
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget

/**
 * Where a push notification points: one window of one subscription. This is the ONLY place push or
 * deep-link extras are read. Extras arrive from outside the process (the FCM payload, or any app that can
 * fire an intent at an exported component), so they are untrusted input: both ids must be canonical
 * UUIDs, and anything else (a path-traversal string, an SQL fragment, a 10 MB blob, a missing key)
 * yields `null` and the caller opens nothing.
 *
 * `UUID.fromString` is deliberately not used: it accepts malformed values such as `1-1-1-1-1`.
 */
object PushTarget {
    const val KEY_WINDOW_ID = "window_id"
    const val KEY_SUBSCRIPTION_ID = "subscription_id"

    private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /** Ids are normalised to lower case so the same window never has two spellings. */
    fun parse(extras: Map<String, String?>?): AlertTarget? {
        val window = extras?.get(KEY_WINDOW_ID)?.takeIf(UUID_REGEX::matches) ?: return null
        val subscription = extras[KEY_SUBSCRIPTION_ID]?.takeIf(UUID_REGEX::matches) ?: return null
        return AlertTarget(subscriptionId = subscription.lowercase(), windowId = window.lowercase())
    }

    /** Reads only the two known keys, and only as strings (a wrongly typed value reads as absent). */
    fun parse(extras: Bundle?): AlertTarget? =
        extras?.let { parse(mapOf(KEY_WINDOW_ID to it.getString(KEY_WINDOW_ID), KEY_SUBSCRIPTION_ID to it.getString(KEY_SUBSCRIPTION_ID))) }
}
