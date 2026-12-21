package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import kotlinx.serialization.Serializable

/** The subscriptions list (a top-level destination). */
@Serializable
data object SubscriptionsRoute

/** Create ([id] null) or edit one subscription. */
@Serializable
data class SubscriptionEditorRoute(val id: String? = null) {
    /** SavedStateHandle key of [id] (type-safe navigation stores a route's properties under their own names). */
    object Args {
        const val ID = "id"
    }
}

/** One subscription and the stories it matches. */
@Serializable
data class SubscriptionDetailRoute(val id: String) {
    object Args {
        const val ID = "id"
    }
}
