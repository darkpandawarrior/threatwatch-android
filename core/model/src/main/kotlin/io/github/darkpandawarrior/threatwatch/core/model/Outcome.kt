package io.github.darkpandawarrior.threatwatch.core.model

/** Why a repository call failed. Sealed so every screen handles every case or fails to compile. */
sealed interface DataError {
    sealed interface Network : DataError {
        data object NoConnection : Network
        data object Timeout : Network
        data class Server(val code: Int) : Network
        data object Unauthorized : Network
        data object Unknown : Network
    }

    data object NotFound : DataError

    /** [field] is the offending request field when the server names one. */
    data class Validation(val field: String?, val message: String) : DataError
}

/**
 * A [DataError] carried as an exception, for the one place Kotlin forces a Throwable: Paging's
 * `LoadResult.Error`. Screens unwrap it with `toDataError()`; nothing else throws it.
 */
class DataException(val error: DataError) : Exception(error.toString())

/** The typed error behind a paging failure; anything that is not a [DataException] is an unexpected `Unknown`. */
fun Throwable.toDataError(): DataError = (this as? DataException)?.error ?: DataError.Network.Unknown

/**
 * Success or a typed [DataError]. Chosen over `kotlin.Result` because `Result` can only carry a
 * Throwable, which would force exhaustive `when` over errors into `is` checks on exceptions.
 */
sealed interface Outcome<out T> {
    data class Success<out T>(val value: T) : Outcome<T>

    data class Failure(val error: DataError) : Outcome<Nothing>

    fun getOrNull(): T? = (this as? Success)?.value

    fun errorOrNull(): DataError? = (this as? Failure)?.error
}

inline fun <T, R> Outcome<T>.map(transform: (T) -> R): Outcome<R> =
    when (this) {
        is Outcome.Success -> Outcome.Success(transform(value))
        is Outcome.Failure -> this
    }

inline fun <T, R> Outcome<T>.fold(
    onSuccess: (T) -> R,
    onFailure: (DataError) -> R,
): R =
    when (this) {
        is Outcome.Success -> onSuccess(value)
        is Outcome.Failure -> onFailure(error)
    }
