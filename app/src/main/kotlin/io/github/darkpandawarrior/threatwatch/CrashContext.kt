package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.install.InstallIdSource
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.core.security.CrashReportKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What every crash report says about the session it came from. Written as it changes, not at report time, so a
 * FATAL crash (which has no chance to collect anything) still carries it:
 *
 * - `backend`: the build flavor (fake or live), set once;
 * - `last_http_status`: the status of the latest response, from the request log, updated as responses arrive;
 * - `screen` and `subscription_id`: from the navigation destination listener, cleared when not applicable;
 * - the user id: the anonymous install id, never the push token, device id or an account value.
 *
 * It lives in `:app` because only `:app` knows where the user is.
 */
@Singleton
class CrashContext
    @Inject
    constructor(
        private val reporter: ErrorReporter,
        private val requestLog: RequestLog,
        private val installId: InstallIdSource,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        fun start(backend: String) {
            reporter.setKey(CrashReportKeys.BACKEND, backend)
            reporter.setKey(CrashReportKeys.SCREEN, NONE)
            reporter.setKey(CrashReportKeys.SUBSCRIPTION_ID, NONE)
            scope.launch { requestLog.lastStatus.filterNotNull().collect { reporter.setKey(CrashReportKeys.LAST_HTTP_STATUS, it.toString()) } }
            scope.launch { reporter.setUserId(installId.get()) }
        }

        /** [args] reads one navigation argument by name. */
        fun onDestination(
            route: String?,
            args: (String) -> String?,
        ) {
            val screen = screenName(route)
            reporter.setKey(CrashReportKeys.SCREEN, screen ?: NONE)
            reporter.setKey(CrashReportKeys.SUBSCRIPTION_ID, subscriptionIdFor(screen, args) ?: NONE)
        }

        companion object {
            const val NONE = "none"
        }
    }

private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

/** `io.x.SubscriptionDetailRoute/{id}` or `...FeedRoute` to `SubscriptionDetailRoute`/`FeedRoute`. */
internal fun screenName(route: String?): String? =
    route?.substringBefore('/')?.substringBefore('?')?.substringAfterLast('.')?.takeIf { it.isNotBlank() }

/** The subscription a screen is about, only where its route carries one, and only if it is a UUID (a key must never hold content). */
internal fun subscriptionIdFor(
    screen: String?,
    args: (String) -> String?,
): String? =
    when (screen) {
        "SubscriptionDetailRoute", "SubscriptionEditorRoute" -> args("id")
        "AlertsRoute", "StoryRoute" -> args("subscriptionId")
        else -> null
    }?.takeIf(UUID_REGEX::matches)?.lowercase()
