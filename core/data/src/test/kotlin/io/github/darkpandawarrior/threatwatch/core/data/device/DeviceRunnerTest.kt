package io.github.darkpandawarrior.threatwatch.core.data.device

import io.github.darkpandawarrior.threatwatch.core.data.RecordingErrorReporter
import androidx.work.ListenableWorker.Result
import io.github.darkpandawarrior.threatwatch.core.data.subscription.ApiHarness
import io.github.darkpandawarrior.threatwatch.core.data.subscription.RecordingSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceRunnerTest {
    private val http = ApiHarness()
    private val store = InMemoryPushTokenStore(PushTokenState(latestToken = "tok-1"))
    private val sink = RecordingSink()
    private val reporter = RecordingErrorReporter()

    @After fun tearDown() = http.close()

    private fun TestScope.runner(signedOut: Boolean = false): DeviceRegistrationRunner {
        val session = SessionManager(FixedTokenSource(), FlagStore(signedOut), appScope())
        advanceUntilIdle() // let the persisted sign-out flag apply
        return DeviceRegistrationRunner(session, store, DeviceRepositoryImpl(http.api, store, { "Acme Phone 1" }, sink), RegistrationLock(), reporter)
    }

    private val deviceJson =
        """{"id":"dev-9","platform":"android","device_label":"Acme Phone 1","created_at":"2026-10-23T12:25:58Z","updated_at":"2026-10-23T12:25:58Z"}"""

    @Test
    fun `register posts the token and stores the device id`() =
        runTest {
            http.enqueue(deviceJson, code = 201)
            assertEquals(DeviceRun.Done, runner().register())
            assertEquals(PushTokenState("tok-1", "tok-1", "dev-9"), store.current)
            val request = http.server.takeRequest()
            assertEquals("/notification-devices", request.path)
            val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
            assertEquals("android", body.getValue("platform").jsonPrimitive.content)
            assertEquals("tok-1", body.getValue("fcm_token").jsonPrimitive.content)
            assertEquals("Acme Phone 1", body.getValue("device_label").jsonPrimitive.content)
        }

    @Test
    fun `signed out finishes without a request, sign-in will enqueue again`() =
        runTest {
            assertEquals(DeviceRun.SkippedSignedOut, runner(signedOut = true).register())
            assertEquals(0, http.server.requestCount)
            assertEquals(true, store.current.isPending)
        }

    @Test
    fun `nothing pending means nothing sent`() =
        runTest {
            store.markRegistered("tok-1", "dev-1")
            assertEquals(DeviceRun.Done, runner().register())
            assertEquals(0, http.server.requestCount)
        }

    @Test
    fun `no token yet means nothing sent`() =
        runTest {
            val empty = InMemoryPushTokenStore()
            val session = SessionManager(FixedTokenSource(), FlagStore(false), appScope())
            val r = DeviceRegistrationRunner(session, empty, DeviceRepositoryImpl(http.api, empty, { "x" }, sink), RegistrationLock(), reporter)
            assertEquals(DeviceRun.Done, r.register())
        }

    @Test
    fun `server and network failures retry and leave the token pending`() =
        runTest {
            val r = runner()
            http.enqueue("{}", code = 500)
            assertEquals(DeviceRun.Retry, r.register())
            http.enqueue("{}", code = 401)
            assertEquals(DeviceRun.Retry, r.register())
            assertEquals(true, store.current.isPending)
        }

    @Test
    fun `a rejected request gives up instead of retrying forever`() =
        runTest {
            http.enqueue("""{"detail":"bad token","field":"fcm_token"}""", code = 422)
            assertEquals(DeviceRun.GaveUp, runner().register())
            assertEquals(true, store.current.isPending)
        }

    @Test
    fun `a revoke after the session has ended carries that session's token`() =
        runTest {
            val repo = DeviceRepositoryImpl(http.api, store, { "x" }, sink)
            store.markRegistered("tok-1", "dev-1")
            http.enqueue("""{"status":"revoked"}""")
            assertEquals(Outcome.Success(Unit), repo.revoke("ended"))
            assertEquals("Bearer ended", http.server.takeRequest().getHeader("Authorization"))
        }

    @Test
    fun `revoke deletes by id and clears local state only when the device is gone`() =
        runTest {
            val gone = Outcome.Success(Unit)
            val repo = DeviceRepositoryImpl(http.api, store, { "x" }, sink)
            store.markRegistered("tok-1", "dev-1")
            http.enqueue("{}", code = 500)
            assertTrue(repo.revoke() is Outcome.Failure)
            assertEquals("DELETE /notification-devices/dev-1", http.server.takeRequest().let { "${it.method} ${it.path}" })
            assertEquals("dev-1", store.current.deviceId)
            http.enqueue("""{"detail":"gone"}""", code = 404)
            assertEquals(gone, repo.revoke(), "already gone is what was asked")
            assertEquals(PushTokenState("tok-1", null, null), store.current)
            assertEquals(gone, repo.revoke(), "no device left is a no-op success")
            assertEquals(2, http.server.requestCount)
        }

    @Test
    fun `each run result maps to a WorkManager result, giving up after the last attempt`() {
        assertEquals(Result.success(), DeviceRun.Done.toWorkResult(0))
        assertEquals(Result.success(), DeviceRun.SkippedSignedOut.toWorkResult(0))
        assertEquals(Result.failure(), DeviceRun.GaveUp.toWorkResult(0))
        assertEquals(Result.retry(), DeviceRun.Retry.toWorkResult(0))
        assertEquals(Result.retry(), DeviceRun.Retry.toWorkResult(MAX_ATTEMPTS - 2))
        assertEquals(Result.failure(), DeviceRun.Retry.toWorkResult(MAX_ATTEMPTS - 1))
    }

    @Test
    fun `408 and 429 are retried`() =
        runTest {
            val runner = runner()
            // OkHttp repeats a 408 once by itself, so it is answered twice.
            for ((code, answers) in listOf(408 to 2, 429 to 1)) {
                repeat(answers) { http.enqueue("""{"detail":"later"}""", code = code) }
                assertEquals(DeviceRun.Retry, runner.register(), "HTTP $code")
            }
            assertTrue(reporter.recorded.isEmpty(), "another run is coming")
        }

    @Test
    fun `a refused registration leaves one non-fatal with the kind and status and nothing else`() =
        runTest {
            val runner = runner()
            for (code in listOf(403, 422)) {
                reporter.recorded.clear()
                http.enqueue("""{"detail":"token tok-1 is not allowed"}""", code = code)

                assertEquals(DeviceRun.GaveUp, runner.register())

                val (throwable, keys) = reporter.recorded.single()
                assertEquals(mapOf("endpoint" to "devices.register", "error" to "Client", "last_http_status" to "$code"), keys)
                assertTrue("tok-1" !in "$throwable $keys")
                assertEquals(null, throwable.cause)
            }
        }

    @Test
    fun `running out of attempts leaves one non-fatal too`() =
        runTest {
            val runner = runner()
            http.enqueue("{}", code = 429)
            assertEquals(DeviceRun.Retry, runner.register(attempt = MAX_ATTEMPTS - 2))
            assertTrue(reporter.recorded.isEmpty())
            http.enqueue("{}", code = 429)
            assertEquals(DeviceRun.Retry, runner.register(attempt = MAX_ATTEMPTS - 1))
            assertEquals("429", reporter.recorded.single().second["last_http_status"])
        }
}
