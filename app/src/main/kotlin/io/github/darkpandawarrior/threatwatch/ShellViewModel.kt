package io.github.darkpandawarrior.threatwatch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationPermissionPrefs
import io.github.darkpandawarrior.threatwatch.core.domain.AlertLinkBus
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppPrefs
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SettingsAction
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget
import io.github.darkpandawarrior.threatwatch.lock.AppLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the app shell itself needs from the data layer: the settings, the pending alert tap and the app lock. */
@HiltViewModel
class ShellViewModel
    @Inject
    constructor(
        private val permissionPrefs: NotificationPermissionPrefs,
        private val alertLinks: AlertLinkBus,
        private val crashContext: CrashContext,
        private val settings: AppSettings,
        private val appLock: AppLock,
        private val reporter: ErrorReporter,
        news: NewsRepository,
        session: SessionManager,
    ) : ViewModel() {
        private val _prefs = MutableStateFlow<AppPrefs?>(null)

        /**
         * The user's settings, or null until DataStore has answered. The system splash holds until then and nothing
         * is drawn before it, so there is no first frame in the wrong theme, or of an app that should be locked.
         */
        val prefs: StateFlow<AppPrefs?> = _prefs.asStateFlow()

        private val _showIntro = MutableStateFlow(false)

        /** Whether the intro pager is on screen. Decided once at start (see init), then changed only by finishing or asking again. */
        val showIntro: StateFlow<Boolean> = _showIntro.asStateFlow()

        /** Why the last unlock attempt failed, for the lock screen. Cancelling is not a failure. */
        var authError by mutableStateOf<String?>(null)
            private set

        /** The app lock setting waiting for the user to prove who they are, or null when the prompt only unlocks. */
        private var pendingLockSetting: Boolean? = null

        /** True while a tapped alert is starting the app and is not on screen yet: the system splash stays. */
        var openingAlert = false

        /** True once the first page of the feed has landed (the splash sketch can leave). */
        val feedReady: StateFlow<Boolean> =
            news.feedTotal.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        /** A session refresh that has lasted long enough to be worth showing. */
        val sessionRefreshing: StateFlow<Boolean> = session.refreshing.showAfter().stateIn(viewModelScope, SharingStarted.Eagerly, false)

        init {
            viewModelScope.launch {
                val first = settings.prefs.first()
                // A first run opens the intro, unless a push tap is waiting: that goes straight to its alert and the
                // intro stays unseen, so it comes next launch instead of being lost.
                _showIntro.value = !first.onboardingSeen && alertLinks.target.value == null
                _prefs.value = first
                settings.prefs.drop(1).collect { _prefs.value = it }
            }
        }

        fun onAssistantFunctions(on: Boolean) {
            viewModelScope.launch { settings.setAssistantFunctions(on) }
        }

        /** Saves one choice; the page, the theme and the cards follow from [prefs]. */
        fun onSettings(action: SettingsAction) {
            viewModelScope.launch {
                when (action) {
                    is SettingsAction.Theme -> settings.setThemeMode(action.mode.name)
                    is SettingsAction.WallpaperColors -> settings.setWallpaperColors(action.on)
                    is SettingsAction.CompactCards -> settings.setCompactCards(action.on)
                    is SettingsAction.ReduceMotion -> settings.setReduceMotion(action.on)
                    is SettingsAction.Start -> settings.setStartScreen(action.screen.name)
                    is SettingsAction.LockDelay -> settings.setLockAfterSeconds(action.after.seconds)
                    // The app lock needs a prompt first (onAuthRequested), and the rest only open something.
                    is SettingsAction.AppLock,
                    SettingsAction.NotificationSettings,
                    SettingsAction.ChannelSettings,
                    SettingsAction.SecuritySettings,
                    SettingsAction.Privacy,
                    SettingsAction.Licences,
                    SettingsAction.ShowIntro,
                    -> Unit
                }
            }
        }

        fun onAuthRequested(lockSetting: Boolean?) {
            pendingLockSetting = lockSetting
            authError = null
        }

        fun onAuthSucceeded() {
            // Unlocked before the setting is saved, so turning the lock on does not lock the app under the user.
            appLock.unlock()
            authError = null
            pendingLockSetting?.let { on -> viewModelScope.launch { settings.setAppLock(on) } }
            pendingLockSetting = null
        }

        fun onAuthFailed(message: String?) {
            authError = message
            pendingLockSetting = null
        }

        fun onIntroFinished() {
            _showIntro.value = false
            viewModelScope.launch { settings.setOnboardingSeen(true) }
        }

        fun onShowIntroAgain() {
            _showIntro.value = true
        }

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

        private val launchLink = MutableStateFlow<LaunchTarget?>(null)

        /** Where a shortcut or the widget asked to land, once the session gate is open (the same rule as [alertToOpen]). */
        val launchToOpen: StateFlow<LaunchTarget?> =
            combine(launchLink, session.state) { target, state -> target.takeIf { state is SessionState.SignedIn } }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)

        fun onLaunchTarget(target: LaunchTarget) {
            launchLink.value = target
        }

        /** Clears only the target that was acted on, so a newer tap that arrived meanwhile is kept. */
        fun onLaunchHandled(target: LaunchTarget) {
            launchLink.compareAndSet(target, null)
        }

        fun onDestination(
            route: String?,
            args: (String) -> String?,
        ) = crashContext.onDestination(route, args)

        fun onAlertOpened(target: AlertTarget) = alertLinks.consume(target)

        /** A filtered list opened from a route it cannot read is a bug; the screen goes back and this records it. */
        fun onUnreadableFilters() = reporter.recordNonFatal(IllegalStateException("Unreadable filtered feed route"))

        fun onNotificationPermissionRequested() {
            viewModelScope.launch { permissionPrefs.markRequested() }
        }
    }
