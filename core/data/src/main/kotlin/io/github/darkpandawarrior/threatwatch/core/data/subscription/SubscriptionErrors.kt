package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import javax.inject.Inject

/**
 * Where non-fatal failures go (5xx and contract breaks; not the user's own 4xx or being offline).
 *
 * PLACEHOLDER: the news lane owns the app-wide `ErrorReporter`. The orchestrator replaces this with it at
 * merge. Public (not internal) only because Hilt must bind it from [SubscriptionDataModule].
 */
fun interface SubscriptionErrorSink {
    fun report(
        error: NetworkError,
        operation: String,
    )
}

/** Default binding until the Crashlytics-backed reporter lands: drops the report. */
class NoOpSubscriptionErrorSink @Inject constructor() : SubscriptionErrorSink {
    override fun report(
        error: NetworkError,
        operation: String,
    ) = Unit
}

internal fun NetworkError.toDataError(): DataError =
    when (this) {
        NetworkError.Unauthorized -> DataError.Network.Unauthorized
        NetworkError.Timeout -> DataError.Network.Timeout
        NetworkError.NoConnection -> DataError.Network.NoConnection
        is NetworkError.Server -> DataError.Network.Server(code)
        is NetworkError.Client ->
            when (code) {
                404 -> DataError.NotFound
                400, 422 -> DataError.Validation(field, message ?: "Rejected by the server")
                else -> DataError.Network.Unknown
            }
        is NetworkError.Serialization, is NetworkError.Unknown -> DataError.Network.Unknown
    }

private fun NetworkError.isWorthReporting() = this is NetworkError.Server || this is NetworkError.Serialization

/** One API call as an [Outcome]: cancellation propagates, every other failure is typed and the serious ones reported. */
internal suspend fun <T> SubscriptionErrorSink.call(
    operation: String,
    block: suspend () -> T,
): Outcome<T> =
    when (val result = apiCall(block)) {
        is NetworkResult.Success -> Outcome.Success(result.value)
        is NetworkResult.Failure -> {
            if (result.error.isWorthReporting()) report(result.error, operation)
            Outcome.Failure(result.error.toDataError())
        }
    }

/** Thrown into a Paging `LoadResult.Error` so the UI can recover the typed error from the throwable. */
class DataErrorException(val error: DataError) : Exception(error.toString())
