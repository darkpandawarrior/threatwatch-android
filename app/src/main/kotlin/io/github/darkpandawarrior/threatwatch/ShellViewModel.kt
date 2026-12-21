package io.github.darkpandawarrior.threatwatch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationPermissionPrefs
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the app shell itself needs from the data layer: today only the "asked for notifications before" bit. */
@HiltViewModel
class ShellViewModel
    @Inject
    constructor(
        private val permissionPrefs: NotificationPermissionPrefs,
    ) : ViewModel() {
        /** Null until DataStore has answered, so the banner does not flash the wrong state on start. */
        val notificationPermissionRequested: StateFlow<Boolean?> =
            permissionPrefs.wasRequested.stateIn(viewModelScope, SharingStarted.Eagerly, null)

        fun onNotificationPermissionRequested() {
            viewModelScope.launch { permissionPrefs.markRequested() }
        }
    }
