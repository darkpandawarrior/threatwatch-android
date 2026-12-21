package io.github.darkpandawarrior.threatwatch.core.data

/**
 * Where non-fatal problems go. The repositories call it for the failures worth a report (5xx and a body
 * that no longer matches the DTO); the Crashlytics implementation arrives with the push lane, and until
 * then [NoOpErrorReporter] is bound so nothing else changes when it does.
 */
interface ErrorReporter {
    fun recordNonFatal(
        throwable: Throwable,
        keys: Map<String, String> = emptyMap(),
    )
}

object NoOpErrorReporter : ErrorReporter {
    override fun recordNonFatal(
        throwable: Throwable,
        keys: Map<String, String>,
    ) = Unit
}
