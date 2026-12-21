package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall

/** Reports what is worth reporting, then converts to the domain error. The only place a [NetworkError] leaves the data layer. */
internal fun ErrorReporter.convert(
    error: NetworkError,
    endpoint: String,
): DataError {
    val failure: Throwable? =
        when (error) {
            is NetworkError.Server -> ServerErrorException(error.code, endpoint)
            is NetworkError.Serialization -> ContractBreakException(endpoint)
            else -> null
        }
    failure?.let { recordNonFatal(it, mapOf("endpoint" to endpoint, "error" to error::class.simpleName.orEmpty())) }
    return error.toDataError()
}

/** One API call to an [Outcome]: transport errors, HTTP errors and bad bodies all become a typed failure, never an exception. */
internal suspend fun <D, M> ErrorReporter.outcome(
    endpoint: String,
    call: suspend () -> D,
    map: (D) -> M,
): Outcome<M> =
    when (val result = apiCall(call)) {
        is NetworkResult.Success -> Outcome.Success(map(result.value))
        is NetworkResult.Failure -> Outcome.Failure(convert(result.error, endpoint))
    }
