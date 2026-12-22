package io.github.darkpandawarrior.threatwatch.feature.debug

import io.github.darkpandawarrior.threatwatch.core.security.PushTarget

/** What the composer holds: the fields of an FCM data message, as text. */
data class PushDraft(
    val subscriptionId: String = "",
    val windowId: String = "",
    val title: String = "",
    val body: String = "",
    val matchedCount: String = "",
) {
    /** The data map a real message would carry. Blank fields are left out, so the alert shows its fallbacks. */
    fun toData(): Map<String, String> =
        mapOf(
            PushTarget.KEY_SUBSCRIPTION_ID to subscriptionId.trim(),
            PushTarget.KEY_WINDOW_ID to windowId.trim(),
            "title" to title,
            "body" to body,
            "matched_count" to matchedCount.trim(),
        ).filterValues { it.isNotBlank() }

    val isSendable: Boolean get() = isAlertId(subscriptionId) && isAlertId(windowId)
}

/** The same rule a real push is held to, asked about one id at a time. */
internal fun isAlertId(value: String): Boolean {
    val id = value.trim()
    return PushTarget.parse(mapOf(PushTarget.KEY_WINDOW_ID to id, PushTarget.KEY_SUBSCRIPTION_ID to id)) != null
}
