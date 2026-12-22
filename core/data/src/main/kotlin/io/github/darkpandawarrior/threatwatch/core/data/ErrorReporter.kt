package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.security.CrashReportKeys

/**
 * Where non-fatal problems and crash context go. For API calls the repositories call [recordNonFatal] only on
 * a 5xx or a body that no longer matches the DTO ([ServerErrorException], [ContractBreakException]); a failed
 * story cache read or write is recorded too, as a [StoryCacheException], and device registration records one when
 * it gives up, whatever the error. Crashlytics lives in `:app`, and
 * [NoOpErrorReporter] serves tests.
 *
 * [setKey], [setUserId] and [log] describe the session a crash happened in. Keys are limited to the allow list
 * in `CrashReportKeys` (the implementation drops anything else). The user id is an anonymous install id.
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
 * The production [ErrorReporter]. Custom keys go through the allow list in `CrashReportKeys` and others are
 * dropped silently; the user id and breadcrumbs pass through as given. An exception from the sink is swallowed,
 * so reporting never crashes the caller.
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

/** This phone's push registration was refused, or its last attempt failed: no push will reach it. */
class RegistrationGivenUpException(
    kind: String,
    status: Int?,
) : Exception("Push registration given up: $kind" + status?.let { " $it" }.orEmpty())

/** A 5xx from [endpoint]. Its own type so Crashlytics groups server faults apart from contract breaks. */
class ServerErrorException(
    val code: Int,
    val endpoint: String,
) : Exception("HTTP $code from $endpoint")

/** A response from [endpoint] that no longer parses into its DTO: the API changed under the app. The body is NOT included. */
class ContractBreakException(
    val endpoint: String,
) : Exception("Response from $endpoint did not match the expected shape")

/**
 * The story cache could not be read or written. Only the type of the cause is kept: a decoder or database
 * message can quote the story it choked on, and a restricted story must not reach the crash reporter.
 */
class StoryCacheException(
    endpoint: String,
    causeType: String,
) : Exception("$endpoint failed with $causeType")

internal fun ErrorReporter.recordCacheFailure(
    endpoint: String,
    cause: Exception,
) = recordNonFatal(StoryCacheException(endpoint, cause.javaClass.simpleName), mapOf("endpoint" to endpoint))
