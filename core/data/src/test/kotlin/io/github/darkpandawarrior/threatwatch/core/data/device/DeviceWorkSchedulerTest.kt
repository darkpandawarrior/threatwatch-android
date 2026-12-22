package io.github.darkpandawarrior.threatwatch.core.data.device

import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.darkpandawarrior.threatwatch.core.database.BackendId
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** What the registrar leaves in WorkManager. The network constraint is never met here, so the work waits. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceWorkSchedulerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val store = InMemoryPushTokenStore(PushTokenState(latestToken = "t1"))

    @Before
    fun setUp() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun registrar(backend: String = "https://one.example.com/") =
        DeviceRegistrar(store, WorkManagerDeviceWorkScheduler(context, BackendId(backend)))

    private fun waiting(): List<UUID> =
        WorkManager.getInstance(context)
            .getWorkInfosByTag(RegisterDeviceWorker::class.java.name)
            .get()
            .filter { it.state == WorkInfo.State.ENQUEUED }
            .map { it.id }

    @Test
    fun `another start leaves the waiting registration, its attempts and its backoff, as they are`() =
        runTest {
            registrar().onSignedIn()
            val first = waiting().single()

            registrar().onSignedIn()

            assertEquals(listOf(first), waiting())
        }

    @Test
    fun `a new token, or a sign-in after a sign-out, starts the registration afresh`() =
        runTest {
            registrar().onSignedIn()
            val first = waiting().single()

            registrar().onSignedIn(afterSignOut = true)
            val second = waiting().single()
            registrar().onNewToken("t2")

            assertNotEquals(first, second)
            assertNotEquals(second, waiting().single())
        }

    @Test
    fun `a build for another backend does not wait out the backoff of the one before`() =
        runTest {
            registrar().onSignedIn()
            val before = waiting()

            registrar("https://two.example.com/").onSignedIn()

            assertEquals(1, (waiting() - before.toSet()).size)
        }
}
