package io.github.darkpandawarrior.threatwatch.core.data.push

import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrar
import io.github.darkpandawarrior.threatwatch.core.data.device.InMemoryPushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.device.RecordingScheduler
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushBootstrapTest {
    private val scheduler = RecordingScheduler()

    private fun TestScope.bootstrap(
        store: InMemoryPushTokenStore,
        fetch: suspend () -> String,
    ) = PushBootstrap(FcmTokenFetcher { fetch() }, store, DeviceRegistrar(store, scheduler), appScope())

    @Test
    fun `a token different from the stored one is registered`() =
        runTest {
            val store = InMemoryPushTokenStore(PushTokenState(latestToken = "old"))
            bootstrap(store) { "new" }.run()
            assertEquals("new", store.current.latestToken)
            assertEquals(listOf("register"), scheduler.calls.toList())
        }

    @Test
    fun `the same token again does not restart a running registration`() =
        runTest {
            val store = InMemoryPushTokenStore(PushTokenState(latestToken = "same"))
            bootstrap(store) { "same" }.run()
            assertEquals(emptyList(), scheduler.calls.toList())
        }

    @Test
    fun `start leaves the first frame alone before it reads the token`() =
        runTest {
            var reads = 0
            bootstrap(InMemoryPushTokenStore()) { reads++; "new" }.start()
            advanceTimeBy(1_000)
            assertEquals(0, reads)
            advanceUntilIdle()
            assertEquals(1, reads)
        }

    @Test
    fun `a failure to read the token is swallowed`() =
        runTest {
            val store = InMemoryPushTokenStore()
            bootstrap(store) { error("no play services") }.run()
            assertEquals(emptyList(), scheduler.calls.toList())
            assertEquals(null, store.current.latestToken)
        }
}
