package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.compose.animation.SharedTransitionScope
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard

/** The alerts destination. Opening a story is [onOpenStory]; `:app` maps it to the story route. */
fun NavGraphBuilder.alertsGraph(
    sharedTransition: SharedTransitionScope,
    onBack: () -> Unit,
    onOpenStory: (subscriptionId: String, story: StoryCard) -> Unit,
    onOpenSubscription: (String) -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
) {
    composable<AlertsRoute> {
        AlertsDestination(
            onBack = onBack,
            onOpenStory = onOpenStory,
            scopes = SharedScopes(sharedTransition, this),
            onOpenSubscription = onOpenSubscription,
            onOpenSubscriptions = onOpenSubscriptions,
        )
    }
}
