package io.github.darkpandawarrior.threatwatch.launch

import android.content.Intent

/**
 * Where an app shortcut or the home-screen widget asks to land. Notification taps have their own validated
 * hand-off ([io.github.darkpandawarrior.threatwatch.core.domain.AlertLinkBus]); this is the same shape for
 * the other launchers: [MainActivity][io.github.darkpandawarrior.threatwatch.MainActivity] publishes, the shell
 * waits for sign-in, the one navigation host acts and then consumes.
 */
sealed interface LaunchTarget {
    /** The feed with the search bar open. */
    data object Search : LaunchTarget

    /** The subscription editor, on top of the subscriptions list so Back lands there. */
    data object NewSubscription : LaunchTarget

    /** The subscriptions list, where every alert is created, paused and read. */
    data object Subscriptions : LaunchTarget

    /** One story from the widget, loaded by its key like any feed story. */
    data class Story(val activityKey: String) : LaunchTarget
}

/**
 * `threatwatch://open/search`, `.../new-subscription`, `.../subscriptions` and `.../story/{activityKey}`. A pure
 * string parse with a whitelist: a shortcut name must match exactly and a story key may only hold letters, digits and
 * `._:~-` up to 128 long, so a crafted link opens nothing.
 */
object LaunchLinks {
    const val SCHEME = "threatwatch"
    const val HOST = "open"
    private const val PREFIX = "$SCHEME://$HOST/"
    // Real keys look like `source_campaign_shadow:srcdoc_rss_feed_<hex>`: the colon is part of them.
    private val KEY = Regex("[A-Za-z0-9._:~-]{1,128}")

    fun uri(target: LaunchTarget): String =
        PREFIX +
            when (target) {
                LaunchTarget.Search -> "search"
                LaunchTarget.NewSubscription -> "new-subscription"
                LaunchTarget.Subscriptions -> "subscriptions"
                is LaunchTarget.Story -> "story/${target.activityKey}"
            }

    fun fromUri(raw: String?): LaunchTarget? {
        if (raw == null || !raw.startsWith(PREFIX)) return null
        val path = raw.substring(PREFIX.length)
        return when {
            path == "search" -> LaunchTarget.Search
            path == "new-subscription" -> LaunchTarget.NewSubscription
            path == "subscriptions" -> LaunchTarget.Subscriptions
            path.startsWith("story/") -> path.removePrefix("story/").takeIf(KEY::matches)?.let(LaunchTarget::Story)
            else -> null
        }
    }

    fun from(intent: Intent?): LaunchTarget? = fromUri(intent?.dataString)
}
