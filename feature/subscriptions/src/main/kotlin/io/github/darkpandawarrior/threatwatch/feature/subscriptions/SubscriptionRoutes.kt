package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import kotlinx.serialization.Serializable

/** The subscriptions list (a top-level destination). */
@Serializable
data object SubscriptionsRoute

/**
 * Create ([id] null) or edit one subscription. A new one can start from [prefill], an encoded `WatchSeed`;
 * [leftOut] then names (`LeftOut`) what the list it came from had that a subscription cannot express.
 */
@Serializable
data class SubscriptionEditorRoute(
    val id: String? = null,
    val prefill: String? = null,
    val leftOut: List<String> = emptyList(),
) {
    /** SavedStateHandle keys (type-safe navigation stores a route's properties under their own names). */
    object Args {
        const val ID = "id"
        const val PREFILL = "prefill"
        const val LEFT_OUT = "leftOut"
    }
}

/** One subscription and the stories it matches. */
@Serializable
data class SubscriptionDetailRoute(val id: String) {
    object Args {
        const val ID = "id"
    }
}
