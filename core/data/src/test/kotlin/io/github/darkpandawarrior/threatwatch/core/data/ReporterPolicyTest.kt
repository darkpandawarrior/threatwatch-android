package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The report policy in one place: only 5xx and serialization failures are worth a non-fatal. */
class ReporterPolicyTest {
    private val reporter = RecordingErrorReporter()

    @Test
    fun `the user's own failures report nothing`() {
        listOf(
            NetworkError.Client(404, null),
            NetworkError.Client(422, "bad", "name"),
            NetworkError.Client(400, null),
            NetworkError.NoConnection,
            NetworkError.Timeout,
            NetworkError.Unauthorized,
            NetworkError.Unknown(RuntimeException("x")),
        ).forEach { reporter.convert(it, "feed") }
        assertTrue(reporter.recorded.isEmpty(), "reported: ${reporter.recorded.map { it.first }}")
    }

    @Test
    fun `a 5xx reports a ServerErrorException that names the code and endpoint`() {
        reporter.convert(NetworkError.Server(503), "subscriptions.list")
        val e = assertIs<ServerErrorException>(reporter.recorded.single().first)
        assertEquals(503, e.code)
        assertEquals("subscriptions.list", e.endpoint)
    }

    @Test
    fun `a body that no longer parses reports a ContractBreakException without the body`() {
        reporter.convert(NetworkError.Serialization("Unexpected JSON token at offset 4: {\"secret\":\"x\"}"), "feed")
        val e = assertIs<ContractBreakException>(reporter.recorded.single().first)
        assertEquals("feed", e.endpoint)
        assertTrue("secret" !in e.message.orEmpty())
    }
}
