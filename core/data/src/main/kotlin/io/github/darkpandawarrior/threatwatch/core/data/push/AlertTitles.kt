package io.github.darkpandawarrior.threatwatch.core.data.push

import io.github.darkpandawarrior.threatwatch.core.data.inReadingOrder
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.call
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import javax.inject.Inject

/** The first story titles of one window, and how many stories the window holds. */
data class WindowTitles(
    val lines: List<String>,
    val total: Int,
)

/** Reads what the expanded alert lists. One small request: the alerts screen loads the whole window itself. */
class AlertTitles
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val errors: SubscriptionErrorSink,
    ) {
        /** Null when there is nothing to list: offline, signed out, an unknown window or a server error. */
        suspend fun of(target: AlertTarget): WindowTitles? {
            val result =
                errors.call("subscriptions.window") {
                    val page = api.getWindowMatches(target.subscriptionId, target.windowId, limit = MAX_LINES, offset = 0)
                    val lines = page.items.map { it.title.inReadingOrder().trim().take(PushContent.MAX_TITLE) }.filter { it.isNotEmpty() }
                    WindowTitles(lines.take(MAX_LINES), page.count)
                }
            return (result as? Outcome.Success)?.value?.takeIf { it.lines.isNotEmpty() }
        }

        internal companion object {
            const val MAX_LINES = 5
        }
    }
