package io.github.darkpandawarrior.threatwatch

import androidx.navigation.NavController
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionEditorRoute

/**
 * Opens the stories behind one notification. An alerts screen already on the stack is removed, with whatever
 * was opened from it. Not `launchSingleTop`: that keeps the entry's ViewModel, which would go on showing the
 * earlier window. With an editor on the stack nothing is removed, so a notification never destroys a draft.
 */
internal fun NavController.openAlert(target: AlertTarget) {
    val editing = runCatching { getBackStackEntry<SubscriptionEditorRoute>() }.isSuccess
    navigate(AlertsRoute(target.subscriptionId, target.windowId)) {
        if (!editing) popUpTo<AlertsRoute> { inclusive = true }
    }
}
