package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.install.InstallIdSource
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.data.session.SessionActions
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.SeededPush
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import io.github.darkpandawarrior.threatwatch.core.security.SecurityPolicy
import io.github.darkpandawarrior.threatwatch.core.security.SecurityPolicyControls
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DebugUiState(
    val isFake: Boolean,
    val config: BackendConfig,
    val signedIn: Boolean,
    val push: PushTokenState,
    val installId: String?,
    val screenProtection: Boolean,
    /** The seeded push needs the fake backend's window; on live there is none. */
    val canFireSeededPush: Boolean,
    /** Fills the composer with ids that open real (fake) data. */
    val seededPush: SeededPush? = null,
)

/** One-shot feedback the screen turns into a snackbar. */
enum class DebugNotice { PushPosted, PushNotShown, NonFatalRecorded, SignedIn, SignedOut, StoryPublished }

/** Thrown on purpose by "Force crash", so a Crashlytics issue is recognisably a test. */
class DebugCrashException : RuntimeException("Intentional test crash from the debug screen")

class DebugTestException : RuntimeException("Intentional test non-fatal from the debug screen")

/**
 * Every control on the debug screen. This module may depend on `:core:network` and `:core:data` (see its build
 * file). It is in the navigation of every fake build and of live debug builds (DEBUG_MENU in :app's build file),
 * but the class is compiled into every variant, so nothing here may be dangerous when reached: the controls only
 * act on the fake backend and on the device itself, and the two crash tests send a report to Firebase.
 */
@HiltViewModel
class DebugViewModel
    @Inject
    constructor(
        private val backend: BackendControls,
        private val session: SessionManager,
        private val sessionActions: SessionActions,
        tokenStore: PushTokenStore,
        private val poster: AlertPoster,
        private val reporter: ErrorReporter,
        private val installIdSource: InstallIdSource,
        private val securityControls: SecurityPolicyControls,
        security: SecurityPolicy,
        val requestLog: RequestLog,
        private val live: LiveCheck,
    ) : ViewModel() {
        private val installId = MutableStateFlow<String?>(null)
        private val _notice = MutableStateFlow<DebugNotice?>(null)
        val notice: StateFlow<DebugNotice?> = _notice.asStateFlow()

        val state: StateFlow<DebugUiState> =
            combine(
                combine(backend.config, session.state, tokenStore.state) { config, s, push -> Triple(config, s is SessionState.SignedIn, push) },
                combine(security.screenProtectionEnabled, installId) { protection, id -> protection to id },
            ) { (config, signedIn, push), (protection, id) ->
                DebugUiState(
                    isFake = backend.isFake,
                    config = config,
                    signedIn = signedIn,
                    push = push,
                    installId = id,
                    screenProtection = protection,
                    canFireSeededPush = backend.seededPush != null,
                    seededPush = backend.seededPush,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialState())

        init {
            viewModelScope.launch { installId.value = installIdSource.get() }
        }

        private fun initialState() =
            DebugUiState(backend.isFake, backend.config.value, true, PushTokenState(), null, true, backend.seededPush != null, backend.seededPush)

        fun setLatency(ms: Long) = backend.update { it.copy(latencyMs = ms.coerceIn(0, MAX_LATENCY_MS)) }

        fun setFailureMode(mode: FailureMode) = backend.update { it.copy(failureMode = mode) }

        fun setFailureScope(scope: FailureScope) = backend.update { it.copy(failureScope = scope) }

        fun setDataSize(
            stories: Int,
            subscriptions: Int,
        ) = backend.update { it.copy(storyCount = stories, subscriptionCount = subscriptions) }

        fun expireTokenNow() = backend.expireTokenNow()

        fun applyPreset(preset: ScenarioPreset) {
            backend.update(preset::applyTo)
            if (preset == ScenarioPreset.ExpiredToken) backend.expireTokenNow()
        }

        /** The fake server publishes its next story and the live check asks for it at once, so the feed reacts. */
        fun publishStory() {
            backend.publishNow()
            live.checkNow()
            _notice.value = DebugNotice.StoryPublished
        }

        fun signIn() {
            viewModelScope.launch {
                sessionActions.signIn()
                // Sign-out emptied the saved feed: ask now, not at the next minute.
                live.checkNow()
                _notice.value = DebugNotice.SignedIn
            }
        }

        fun signOut() {
            viewModelScope.launch {
                sessionActions.signOut()
                _notice.value = DebugNotice.SignedOut
            }
        }

        /**
         * Posts what a real FCM DATA message for the seeded window would post: the same map goes through the same
         * [PushContent.from] and the same poster as `ThreatWatchMessagingService`, so a tap on it exercises the
         * real parse, notification and routing path.
         */
        fun fireSeededPush() {
            val seed = backend.seededPush ?: return
            sendPush(
                PushDraft(seed.subscriptionId, seed.windowId, seed.title, seed.body, seed.matchedCount.toString()),
            )
        }

        /**
         * A push for a window the server does not have: the alert keeps its fallback text, groups with any other
         * alert, and the tap lands on the not-found screen.
         */
        fun fireExpiredWindowPush() {
            sendPush(PushDraft(subscriptionId = backend.seededPush?.subscriptionId ?: UNKNOWN_ID, windowId = UNKNOWN_ID))
        }

        /** Sends nothing unless both ids pass the rule a real push is held to. */
        fun sendPush(draft: PushDraft) {
            val content = PushContent.from(notificationTitle = null, notificationBody = null, data = draft.toData()) ?: return
            viewModelScope.launch {
                _notice.value = if (poster.deliver(content)) DebugNotice.PushPosted else DebugNotice.PushNotShown
            }
        }

        fun recordTestNonFatal() {
            reporter.log("debug: test non-fatal")
            reporter.recordNonFatal(DebugTestException())
            _notice.value = DebugNotice.NonFatalRecorded
        }

        /** Crashes the process on the calling (main) thread. The screen asks for confirmation first. */
        fun crashNow(): Nothing = throw DebugCrashException()

        fun setScreenProtection(enabled: Boolean) = securityControls.setScreenProtectionEnabled(enabled)

        fun clearRequestLog() = requestLog.clear()

        fun noticeShown() {
            _notice.value = null
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val MAX_LATENCY_MS = 10_000L

            /** A well formed id that the backend never issued. */
            const val UNKNOWN_ID = "00000000-0000-4000-8000-000000000000"
        }
    }
