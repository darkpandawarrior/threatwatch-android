package io.github.darkpandawarrior.threatwatch.core.data.push

import android.content.Intent
import android.net.Uri
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.security.PushTarget

/**
 * `threatwatch://alerts/{subscriptionId}/{windowId}`: the link our own notification carries and the one `adb`
 * can fire. Every way into an [AlertTarget] goes through [PushTarget], so there is one validator: a link, an
 * intent extra from a system-tray push, or anything else that is not two canonical UUIDs opens nothing.
 */
object AlertLinks {
    const val SCHEME = "threatwatch"
    const val HOST = "alerts"
    private const val PREFIX = "$SCHEME://$HOST/"

    fun uri(target: AlertTarget): Uri =
        Uri.Builder().scheme(SCHEME).authority(HOST).appendPath(target.subscriptionId).appendPath(target.windowId).build()

    /** Pure string parse (no `android.net.Uri`), so it runs in a plain JVM test. */
    fun fromUri(raw: String?): AlertTarget? {
        if (raw == null || !raw.startsWith(PREFIX, ignoreCase = true)) return null
        val parts = raw.substring(PREFIX.length).substringBefore('?').substringBefore('#').trimEnd('/').split('/')
        if (parts.size != 2) return null
        return PushTarget.parse(mapOf(PushTarget.KEY_SUBSCRIPTION_ID to parts[0], PushTarget.KEY_WINDOW_ID to parts[1]))?.toTarget()
    }

    /** [get] reads one extra by key; only `subscription_id` and `window_id` are asked for. */
    fun fromExtras(get: (String) -> String?): AlertTarget? =
        PushTarget.parse(
            mapOf(
                PushTarget.KEY_SUBSCRIPTION_ID to get(PushTarget.KEY_SUBSCRIPTION_ID),
                PushTarget.KEY_WINDOW_ID to get(PushTarget.KEY_WINDOW_ID),
            ),
        )?.toTarget()

    /**
     * The target an incoming intent asks for: the data link first (our PendingIntent, `adb`), then the extras
     * (FCM puts a system-tray push's data map into the launcher intent's extras). A malformed bundle reads as none.
     */
    fun from(intent: Intent?): AlertTarget? =
        intent?.let {
            fromUri(it.dataString) ?: runCatching { PushTarget.parse(it.extras)?.toTarget() }.getOrNull()
        }

    private fun PushTarget.toTarget() = AlertTarget(subscriptionId = subscriptionId, windowId = windowId)
}
