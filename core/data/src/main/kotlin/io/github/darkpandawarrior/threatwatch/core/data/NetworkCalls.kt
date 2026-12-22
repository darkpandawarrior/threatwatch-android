package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall

/** Records a non-fatal for a 5xx or a body that no longer parses, then converts to the domain error. */
internal fun ErrorReporter.convert(
    error: NetworkError,
    endpoint: String,
): DataError {
    // The kind is spelled out: R8 renames the classes, and mapping files do not cover custom key values.
    val failure: Pair<String, Throwable>? =
        when (error) {
            is NetworkError.Server -> "Server" to ServerErrorException(error.code, endpoint)
            is NetworkError.Serialization -> "Serialization" to ContractBreakException(endpoint)
            else -> null
        }
    failure?.let { (kind, throwable) -> recordNonFatal(throwable, mapOf("endpoint" to endpoint, "error" to kind)) }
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
