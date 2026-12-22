package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.designsystem.navigation.navigateOnce
import androidx.compose.animation.SharedTransitionScope
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard

/**
 * The subscriptions destinations: list, editor, detail. The module owns the moves between its own screens; the one
 * move out of it, opening a match as a story, is [onOpenStory] because features never depend on each other
 * (`:app` maps it to the story route). Plain Navigation, so predictive back and the shared transitions work as
 * anywhere else.
 */
fun NavGraphBuilder.subscriptionsGraph(
    navController: NavHostController,
    sharedTransition: SharedTransitionScope,
    onOpenStory: (subscriptionId: String, story: StoryCard) -> Unit,
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onOpenSubscriptions: () -> Unit = { navController.navigateUp() },
) {
    composable<SubscriptionsRoute> {
        SubscriptionsDestination(
            onOpen = navController::openListed,
            onCreate = navController::openNewSubscription,
            scopes = SharedScopes(sharedTransition, this),
        )
    }
    composable<SubscriptionEditorRoute> {
        SubscriptionEditorDestination(
            onClose = { navController.navigateUp() },
            scopes = SharedScopes(sharedTransition, this),
            onOpenFiltered = onOpenFiltered,
            onOpenSubscriptions = onOpenSubscriptions,
            onCreated = { id ->
                navController.navigateOnce(SubscriptionDetailRoute(id)) { popUpTo<SubscriptionEditorRoute> { inclusive = true } }
            },
        )
    }
    composable<SubscriptionDetailRoute> {
        SubscriptionDetailDestination(
            onBack = { navController.navigateUp() },
            onEdit = { id -> navController.navigateOnce(SubscriptionEditorRoute(id)) },
            onOpenStory = onOpenStory,
            scopes = SharedScopes(sharedTransition, this),
            onOpenFiltered = onOpenFiltered,
            onOpenSubscriptions = onOpenSubscriptions,
        )
    }
}

/** The list's own two moves, apart from the graph so they can be tested without its screens. */
internal fun NavController.openListed(id: String) = navigateOnce(SubscriptionDetailRoute(id))

internal fun NavController.openNewSubscription() = navigateOnce(SubscriptionEditorRoute())
