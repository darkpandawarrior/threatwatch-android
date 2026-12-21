package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.convert
import io.github.darkpandawarrior.threatwatch.core.data.isReportable
import io.github.darkpandawarrior.threatwatch.core.data.toDataError
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import javax.inject.Inject

/**
 * Where non-fatal failures go (5xx and contract breaks; not the user's own 4xx or being offline). Kept as
 * the subscription calls' narrow seam so their tests can record reports; [ReporterSubscriptionErrorSink]
 * binds it to the app-wide [ErrorReporter]. Public only because Hilt binds it from `SubscriptionDataModule`.
 */
fun interface SubscriptionErrorSink {
    fun report(
        error: NetworkError,
        operation: String,
    )
}

/** The production sink: hands the failure to the shared reporter, which decides what is worth a non-fatal. */
class ReporterSubscriptionErrorSink @Inject constructor(private val reporter: ErrorReporter) : SubscriptionErrorSink {
    override fun report(
        error: NetworkError,
        operation: String,
    ) {
        reporter.convert(error, operation)
    }
}

/** One API call as an [Outcome]: cancellation propagates, every other failure is typed and the serious ones reported. */
internal suspend fun <T> SubscriptionErrorSink.call(
    operation: String,
    block: suspend () -> T,
): Outcome<T> =
    when (val result = apiCall(block)) {
        is NetworkResult.Success -> Outcome.Success(result.value)
        is NetworkResult.Failure -> {
            if (result.error.isReportable()) report(result.error, operation)
            Outcome.Failure(result.error.toDataError())
        }
    }

/** Thrown into a Paging `LoadResult.Error` so the UI can recover the typed error from the throwable. */
class DataErrorException(val error: DataError) : Exception(error.toString())
