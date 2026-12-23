package io.github.darkpandawarrior.threatwatch.core.data.push

import io.github.darkpandawarrior.threatwatch.core.data.inReadingOrder
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.security.PushTarget

/**
 * What a push says, however it arrived. The backend may send a `notification` message (title and body in the
 * notification block, shown by the system when the app is in the background) or a data-only message (we show
 * it), and the contract does not say which, so [from] accepts both: the notification block wins, the data
 * map fills the gaps. Everything in it is untrusted input from outside the process:
 *
 * - the ids must be canonical UUIDs ([PushTarget]); a push without both is ignored (`null`), not shown;
 * - `matched_count` is a STRING on the wire (FCM data values are all strings): a non-number reads as 0;
 * - text is length-capped so a hostile payload cannot post a megabyte notification, and loses the characters that
 *   would reorder it on screen.
 */
data class PushContent(
    val target: AlertTarget,
    val title: String?,
    val body: String?,
    val matchedCount: Int,
) {
    companion object {
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
        const val KEY_MATCHED_COUNT = "matched_count"
        const val MAX_TITLE = 120
        const val MAX_BODY = 500

        fun from(
            notificationTitle: String?,
            notificationBody: String?,
            data: Map<String, String?>,
        ): PushContent? {
            val ids = PushTarget.parse(data) ?: return null
            return PushContent(
                target = AlertTarget(subscriptionId = ids.subscriptionId, windowId = ids.windowId),
                title = (notificationTitle ?: data[KEY_TITLE])?.inReadingOrder()?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TITLE),
                body = (notificationBody ?: data[KEY_BODY])?.inReadingOrder()?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_BODY),
                matchedCount = data[KEY_MATCHED_COUNT]?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            )
        }
    }
}
