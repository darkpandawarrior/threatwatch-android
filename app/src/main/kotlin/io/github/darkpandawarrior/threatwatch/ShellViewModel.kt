package io.github.darkpandawarrior.threatwatch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationPermissionPrefs
import io.github.darkpandawarrior.threatwatch.core.domain.AlertLinkBus
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the app shell itself needs from the data layer: the "asked for notifications before" bit and the pending alert tap. */
@HiltViewModel
class ShellViewModel
    @Inject
    constructor(
        private val permissionPrefs: NotificationPermissionPrefs,
        private val alertLinks: AlertLinkBus,
        private val crashContext: CrashContext,
        session: SessionManager,
    ) : ViewModel() {
        /** Null until DataStore has answered, so the banner does not flash the wrong state on start. */
        val notificationPermissionRequested: StateFlow<Boolean?> =
            permissionPrefs.wasRequested.stateIn(viewModelScope, SharingStarted.Eagerly, null)

        /**
         * The alert a tap asked for, once the session gate is open: a signed-out user would only meet a 401, so
         * the tap waits in the bus (it is not lost) until sign-in.
         */
        val alertToOpen: StateFlow<AlertTarget?> =
            combine(alertLinks.target, session.state) { target, state -> target.takeIf { state is SessionState.SignedIn } }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)

        fun onDestination(
            route: String?,
            args: (String) -> String?,
        ) = crashContext.onDestination(route, args)

        fun onAlertOpened(target: AlertTarget) = alertLinks.consume(target)

        fun onNotificationPermissionRequested() {
            viewModelScope.launch { permissionPrefs.markRequested() }
        }
    }
