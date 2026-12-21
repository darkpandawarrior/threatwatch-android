package io.github.darkpandawarrior.threatwatch.core.network.error

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class ApiCallTest {
    private fun http(code: Int, body: String = "") =
        HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

    private suspend fun failureOf(block: suspend () -> Unit): NetworkError =
        assertIs<NetworkResult.Failure>(apiCall(block)).error

    @Test
    fun `success wraps the value`() =
        runTest {
            assertEquals(NetworkResult.Success(42), apiCall { 42 })
        }

    @Test
    fun `401 maps to Unauthorized`() =
        runTest { assertEquals(NetworkError.Unauthorized, failureOf { throw http(401) }) }

    @Test
    fun `5xx maps to Server with the code`() =
        runTest { assertEquals(NetworkError.Server(503), failureOf { throw http(503, """{"detail":"internal error"}""") }) }

    @Test
    fun `4xx maps to Client and carries detail and field from the body`() =
        runTest {
            val error = failureOf { throw http(422, """{"detail":"name is required","field":"name"}""") }
            assertEquals(NetworkError.Client(422, "name is required", "name"), error)
        }

    @Test
    fun `4xx with an unreadable body still maps to Client`() =
        runTest {
            val error = assertIs<NetworkError.Client>(failureOf { throw http(404, "<html>nope</html>") })
            assertEquals(404, error.code)
        }

    @Test
    fun `read timeout, offline and bad payload each get their own error`() =
        runTest {
            assertEquals(NetworkError.Timeout, failureOf { throw SocketTimeoutException("timeout") })
            assertEquals(NetworkError.NoConnection, failureOf { throw UnknownHostException("host") })
            assertEquals(NetworkError.NoConnection, failureOf { throw IOException("reset") })
            assertEquals(NetworkError.Serialization("bad"), failureOf { throw SerializationException("bad") })
            assertIs<NetworkError.Unknown>(failureOf { throw IllegalStateException("boom") })
        }

    @Test
    fun `cancellation is rethrown, never turned into a failure`() =
        runTest {
            assertFailsWith<CancellationException> { apiCall<Unit> { throw CancellationException("cancelled") } }
        }

    @Test
    fun `apiCallEmpty treats a non-2xx Response as a failure and 204 as success`() =
        runTest {
            assertEquals(NetworkResult.Success(Unit), apiCallEmpty { Response.success(204, Unit) })
            val error = assertIs<NetworkResult.Failure>(apiCallEmpty { Response.error(404, "".toResponseBody()) }).error
            assertIs<NetworkError.Client>(error)
        }
}
