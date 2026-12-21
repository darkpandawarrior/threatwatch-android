package io.github.darkpandawarrior.threatwatch.feature.alerts

import kotlinx.serialization.Serializable

/** One sent push window of one subscription: where a notification tap lands. Reached from `:app`, not from the tab bar. */
@Serializable
data class AlertsRoute(
    val subscriptionId: String,
    val windowId: String,
) {
    /** SavedStateHandle keys (type-safe navigation stores a route's properties under their own names). */
    object Args {
        const val SUBSCRIPTION_ID = "subscriptionId"
        const val WINDOW_ID = "windowId"
    }
}
