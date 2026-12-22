package io.github.darkpandawarrior.threatwatch

import androidx.navigation.NavController
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsRoute

/**
 * Opens the stories behind one notification. An alerts screen already on the stack is removed, with whatever
 * was opened from it. Not `launchSingleTop`: that keeps the entry's ViewModel, which would go on showing the
 * earlier window.
 */
internal fun NavController.openAlert(target: AlertTarget) {
    navigate(AlertsRoute(target.subscriptionId, target.windowId)) { popUpTo<AlertsRoute> { inclusive = true } }
}
