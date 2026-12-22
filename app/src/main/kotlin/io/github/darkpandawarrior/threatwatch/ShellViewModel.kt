package io.github.darkpandawarrior.threatwatch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationPermissionPrefs
import io.github.darkpandawarrior.threatwatch.core.domain.AlertLinkBus
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget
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

/** What the app shell itself needs from the data layer: the "asked for notifications before" bit and the pending alert tap. */
@HiltViewModel
class ShellViewModel
    @Inject
    constructor(
        private val permissionPrefs: NotificationPermissionPrefs,
        private val alertLinks: AlertLinkBus,
        private val crashContext: CrashContext,
        private val settings: AppSettings,
        news: NewsRepository,
        session: SessionManager,
    ) : ViewModel() {
        private val prefsLoaded = MutableStateFlow(false)
        private val _themeMode = MutableStateFlow(ThemeMode.Default)

        /** The theme to paint. Until [ready] it is the default; the splash screen stays up so nobody sees that. */
        val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

        private val _showIntro = MutableStateFlow(false)

        /** Whether the intro pager is on screen. Decided once at start (see init), then changed only by finishing or asking again. */
        val showIntro: StateFlow<Boolean> = _showIntro.asStateFlow()

        /** False until the stored settings and the intro decision are known: the system splash holds until then. */
        val ready: StateFlow<Boolean> = prefsLoaded.asStateFlow()

        /** True once the first page of the feed has landed (the splash sketch can leave). */
        val feedReady: StateFlow<Boolean> =
            news.feedTotal.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        /** A session refresh that has lasted long enough to be worth showing. */
        val sessionRefreshing: StateFlow<Boolean> = session.refreshing.showAfter().stateIn(viewModelScope, SharingStarted.Eagerly, false)

        init {
            viewModelScope.launch {
                val first = settings.prefs.first()
                _themeMode.value = ThemeMode.fromName(first.themeMode)
                // A first run opens the intro, unless a push tap is waiting: that goes straight to its alert and the
                // intro stays unseen, so it comes next launch instead of being lost.
                _showIntro.value = !first.onboardingSeen && alertLinks.target.value == null
                prefsLoaded.value = true
                settings.prefs.drop(1).collect { _themeMode.value = ThemeMode.fromName(it.themeMode) }
            }
        }

        fun onThemeMode(mode: ThemeMode) {
            _themeMode.value = mode
            viewModelScope.launch { settings.setThemeMode(mode.name) }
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

        fun onNotificationPermissionRequested() {
            viewModelScope.launch { permissionPrefs.markRequested() }
        }
    }
