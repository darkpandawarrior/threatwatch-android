package io.github.darkpandawarrior.threatwatch.core.network.error

/** What can go wrong with a request, as a closed set the UI and the error reporter can both switch over. */
sealed interface NetworkError {
    /** 401 that survived the one allowed refresh-and-retry (or the user is signed out). */
    data object Unauthorized : NetworkError

    /** A connect or read timeout. */
    data object Timeout : NetworkError

    /** No route to the server: offline, DNS failure, connection refused or reset. */
    data object NoConnection : NetworkError

    /** 5xx. Worth a non-fatal report: the server broke, not the user. */
    data class Server(val code: Int) : NetworkError

    /** 4xx other than 401. [message] and [field] come from the `{"detail", "field"}` error body when present. */
    data class Client(val code: Int, val message: String?, val field: String? = null) : NetworkError

    /** The body did not match the DTO. Worth a non-fatal report: the contract moved. */
    data class Serialization(val message: String?) : NetworkError

    data class Unknown(val cause: Throwable) : NetworkError
}

sealed interface NetworkResult<out T> {
    data class Success<T>(val value: T) : NetworkResult<T>

    data class Failure(val error: NetworkError) : NetworkResult<Nothing>
}

/** A [NetworkError] as an exception, for callers that prefer `try` over [NetworkResult]. */
class NetworkException(val error: NetworkError) : Exception(error.toString())

fun <T> NetworkResult<T>.getOrNull(): T? = (this as? NetworkResult.Success)?.value

fun <T> NetworkResult<T>.getOrThrow(): T =
    when (this) {
        is NetworkResult.Success -> value
        is NetworkResult.Failure -> throw NetworkException(error)
    }
