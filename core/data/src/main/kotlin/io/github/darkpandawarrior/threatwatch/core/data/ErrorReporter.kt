package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.security.CrashReportKeys

/**
 * Where non-fatal problems and crash context go. The repositories call [recordNonFatal] only for the failures
 * worth a report (5xx and a body that no longer matches the DTO: see [ServerErrorException] and
 * [ContractBreakException]); the Crashlytics implementation lives in `:app`, and [NoOpErrorReporter] serves tests.
 *
 * [setKey], [setUserId] and [log] describe the session a crash happened in. Keys are limited to the allow list
 * in `CrashReportKeys` (the implementation drops anything else) and the user id is an anonymous install id.
 */
interface ErrorReporter {
    fun recordNonFatal(
        throwable: Throwable,
        keys: Map<String, String> = emptyMap(),
    )

    fun setKey(
        key: String,
        value: String,
    ) = Unit

    fun setUserId(id: String) = Unit

    /** A breadcrumb that is attached to the next report. Never put a payload, token or story text in it. */
    fun log(message: String) = Unit
}

object NoOpErrorReporter : ErrorReporter {
    override fun recordNonFatal(
        throwable: Throwable,
        keys: Map<String, String>,
    ) = Unit
}

/** The few calls the app needs from a crash backend. `:app` implements it with Crashlytics; tests record it. */
interface CrashSink {
    fun setCustomKey(key: String, value: String)

    fun setUserId(id: String)

    fun log(message: String)

    fun recordException(throwable: Throwable)
}

/**
 * The production [ErrorReporter]: every call is filtered through the crash-key allow list (`CrashReportKeys`),
 * and nothing it does can throw into the caller, because a reporter that crashes the app it watches is worse
 * than none. Keys outside the list are dropped silently.
 */
class AllowListedErrorReporter(private val sink: CrashSink) : ErrorReporter {
    override fun recordNonFatal(
        throwable: Throwable,
        keys: Map<String, String>,
    ) = safely {
        CrashReportKeys.filter(keys).forEach { (k, v) -> sink.setCustomKey(k, v) }
        sink.recordException(throwable)
    }

    override fun setKey(
        key: String,
        value: String,
    ) = safely { if (key in CrashReportKeys.allowed) sink.setCustomKey(key, value) }

    override fun setUserId(id: String) = safely { sink.setUserId(id) }

    override fun log(message: String) = safely { sink.log(message) }

    private inline fun safely(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
            // Firebase not initialised (placeholder project) or a sink bug: reporting is best effort.
        }
    }
}

/** A 5xx from [endpoint]. Its own type so Crashlytics groups server faults apart from contract breaks. */
class ServerErrorException(
    val code: Int,
    val endpoint: String,
) : Exception("HTTP $code from $endpoint")

/** A response from [endpoint] that no longer parses into its DTO: the API changed under the app. The body is NOT included. */
class ContractBreakException(
    val endpoint: String,
) : Exception("Response from $endpoint did not match the expected shape")
