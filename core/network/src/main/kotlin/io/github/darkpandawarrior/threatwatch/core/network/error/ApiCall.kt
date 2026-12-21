package io.github.darkpandawarrior.threatwatch.core.network.error

import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Runs one API call and turns every failure into a [NetworkError]. Retrofit's suspend functions are
 * main-safe (the call runs on OkHttp's dispatcher), so there is deliberately no `withContext(IO)` here.
 *
 * [CancellationException] is rethrown untouched: swallowing it would break structured concurrency,
 * and a cancelled search must stay cancelled.
 */
suspend fun <T> apiCall(block: suspend () -> T): NetworkResult<T> =
    try {
        NetworkResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        NetworkResult.Failure(e.toNetworkError())
    }

/** For `Response<Unit>` endpoints (the 204 delete): a non-2xx response becomes a failure like any other. */
suspend fun apiCallEmpty(block: suspend () -> Response<Unit>): NetworkResult<Unit> =
    apiCall {
        val response = block()
        if (!response.isSuccessful) throw HttpException(response)
    }

internal fun Throwable.toNetworkError(): NetworkError =
    when (this) {
        is HttpException -> toNetworkError()
        // SocketTimeoutException is an IOException, so it must be tested first.
        is SocketTimeoutException -> NetworkError.Timeout
        is IOException -> NetworkError.NoConnection
        is SerializationException -> NetworkError.Serialization(message)
        else -> NetworkError.Unknown(this)
    }

private fun HttpException.toNetworkError(): NetworkError {
    val code = code()
    return when {
        code == 401 -> NetworkError.Unauthorized
        code >= 500 -> NetworkError.Server(code)
        else -> {
            val body = parseErrorBody()
            NetworkError.Client(code, body?.get("detail")?.stringOrNull() ?: message(), body?.get("field")?.stringOrNull())
        }
    }
}

/** The API documents no error schema; the backend sends `{"detail": "..."}` and sometimes `"field"`. Be lenient. */
private fun HttpException.parseErrorBody(): JsonObject? =
    runCatching {
        val raw = response()?.errorBody()?.string().orEmpty()
        ThreatWatchJson.parseToJsonElement(raw).jsonObject
    }.getOrNull()

private fun kotlinx.serialization.json.JsonElement.stringOrNull(): String? =
    runCatching { jsonPrimitive.contentOrNull }.getOrNull()
