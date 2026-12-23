package io.github.darkpandawarrior.threatwatch.core.data.push

import io.github.darkpandawarrior.threatwatch.core.data.inReadingOrder
import io.github.darkpandawarrior.threatwatch.core.data.parseInstant
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.call
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import java.time.Instant
import javax.inject.Inject

/** The first story titles of one window, and how many stories the window holds. */
data class WindowTitles(
    val lines: List<String>,
    val total: Int,
    /** For the picture: one for each line whose time the server sent in a form that reads. */
    val stories: List<AlertStory> = emptyList(),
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
                    val listed =
                        page.items
                            .map { it to it.title.inReadingOrder().trim().take(PushContent.MAX_TITLE) }
                            .filter { it.second.isNotEmpty() }
                            .take(MAX_LINES)
                    val stories =
                        listed.mapNotNull { (item, _) ->
                            val at = parseInstant(item.publishedTs)
                            val section = item.sectionLabel.inReadingOrder().trim().take(MAX_SECTION)
                            AlertStory(at, section).takeIf { at != Instant.EPOCH }
                        }
                    WindowTitles(listed.map { it.second }, page.count, stories)
                }
            return (result as? Outcome.Success)?.value?.takeIf { it.lines.isNotEmpty() }
        }

        internal companion object {
            const val MAX_LINES = 5
            private const val MAX_SECTION = 60
        }
    }
