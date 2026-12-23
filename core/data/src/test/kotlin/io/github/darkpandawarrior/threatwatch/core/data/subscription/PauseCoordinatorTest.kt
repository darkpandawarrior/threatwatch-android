package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PauseCoordinatorTest {
    /** A server with latency: remembers the paused flag per id and every request in order. */
    private class FakeServer(
        private val latency: Long = 100,
        initial: Map<String, Boolean> = emptyMap(),
        private val failIds: Set<String> = emptySet(),
        /** The write is applied and only the response is lost. */
        private val lostReplyIds: Set<String> = emptySet(),
        var readFails: Boolean = false,
    ) : PauseSender {
        val paused = initial.toMutableMap()
        val sent = CopyOnWriteArrayList<Pair<String, Boolean>>()
        private var revision = 0

        override suspend fun send(
            id: String,
            paused: Boolean,
        ): Outcome<io.github.darkpandawarrior.threatwatch.core.model.Subscription> {
            sent += id to paused
            delay(latency)
            if (id in failIds) return Outcome.Failure(DataError.Network.Timeout)
            this.paused[id] = paused
            // updatedAt moves forward on every write, like the real server.
            revision++
            return if (id in lostReplyIds) Outcome.Failure(DataError.Network.Timeout) else Outcome.Success(copyOf(id))
        }

        override suspend fun read(id: String): Outcome<io.github.darkpandawarrior.threatwatch.core.model.Subscription> {
            delay(latency)
            return if (readFails) Outcome.Failure(DataError.Network.NoConnection) else Outcome.Success(copyOf(id))
        }

        fun copyOf(id: String) = model(id, paused.getValue(id), updatedAt = "2026-10-24T00:00:%02dZ".format(revision))
    }

    private fun TestScope.coordinator(
        server: FakeServer,
        cache: SubscriptionCache = SubscriptionCache(),
    ) = PauseCoordinator(server, cache, appScope())

    @Test
    fun `five rapid taps end on the last tap with at most two requests`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false))
            val c = coordinator(server)
            listOf(true, false, true, false, true).forEach {
                c.setPaused("a", it)
                delay(10)
            }
            assertEquals(true, c.states.value["a"]?.desired, "the switch follows the finger immediately")
            advanceUntilIdle()
            val s = c.states.value.getValue("a")
            assertEquals(PauseUiState(desired = true, confirmed = true, syncing = false), s)
            assertEquals(true, server.paused["a"], "UI == server")
            assertTrue(server.sent.size <= 2, "sent ${server.sent}")
        }

    @Test
    fun `taps back to back with no gap cost nothing when they end where they started`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false))
            val c = coordinator(server)
            c.setPaused("a", true)
            c.setPaused("a", false)
            advanceUntilIdle()
            assertEquals(0, server.sent.size)
            assertEquals(PauseUiState(desired = false, confirmed = false, syncing = false), c.states.value["a"])
        }

    @Test
    fun `spaced taps that end on the original value stay consistent with at most two requests`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false))
            val c = coordinator(server)
            c.setPaused("a", true)
            delay(10)
            c.setPaused("a", false)
            advanceUntilIdle()
            assertEquals(false, server.paused["a"])
            assertEquals(PauseUiState(desired = false, confirmed = false, syncing = false), c.states.value["a"])
            assertTrue(server.sent.size <= 2, "sent ${server.sent}")
        }

    @Test
    fun `a late success never overwrites a newer tap`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false))
            val c = coordinator(server)
            c.setPaused("a", true) // request in flight until t=100
            delay(50)
            c.setPaused("a", false)
            advanceTimeBy(60) // t=110: the first response (true) has landed, the second request (false) is in flight
            val mid = c.states.value.getValue("a")
            assertEquals(false, mid.desired, "the newer tap survives the older response")
            assertEquals(true, mid.confirmed)
            assertTrue(mid.syncing)
            advanceUntilIdle()
            assertEquals(listOf("a" to true, "a" to false), server.sent.toList())
            assertEquals(PauseUiState(desired = false, confirmed = false, syncing = false), c.states.value["a"])
        }

    @Test
    fun `a failure reverts, flags the error and emits one event`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false), failIds = setOf("a"))
            val c = coordinator(server)
            val events = CopyOnWriteArrayList<PauseEvent>()
            appScope().launchCollect(c.events, events)
            c.setPaused("a", true)
            advanceUntilIdle()
            assertEquals(PauseUiState(desired = false, confirmed = false, syncing = false, lastError = DataError.Network.Timeout), c.states.value["a"])
            assertEquals(listOf<PauseEvent>(PauseEvent.Failed("a", DataError.Network.Timeout)), events.toList())
        }

    @Test
    fun `a new failure is untold even when a screen marked the one before during the request`() =
        runTest {
            val c = coordinator(FakeServer(initial = mapOf("a" to false), failIds = setOf("a")))
            c.setPaused("a", true)
            // A screen still acting on the last failure, after the next tap has gone out.
            c.markFailureReported("a")
            advanceUntilIdle()
            assertEquals(DataError.Network.Timeout, c.states.value["a"]?.lastError)
            assertEquals(false, c.states.value["a"]?.reported)
        }

    @Test
    fun `a failure after the user tapped back is not an error to show`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false), failIds = setOf("a"))
            val c = coordinator(server)
            val events = CopyOnWriteArrayList<PauseEvent>()
            appScope().launchCollect(c.events, events)
            c.setPaused("a", true)
            delay(10)
            c.setPaused("a", false)
            advanceUntilIdle()
            assertTrue(events.isEmpty())
            assertEquals(PauseUiState(desired = false, confirmed = false, syncing = false), c.states.value["a"])
            assertNull(c.states.value["a"]?.lastError)
        }

    @Test
    fun `a lost response is read back, so a tap back to the old value still reaches the server`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false), lostReplyIds = setOf("a"))
            val c = coordinator(server)
            c.setPaused("a", true)
            delay(10)
            c.setPaused("a", false) // the server is about to apply "paused" and lose the reply
            advanceUntilIdle()
            assertEquals(false, server.paused["a"], "UI == server")
            assertEquals(false, c.states.value["a"]?.desired)
            assertEquals(false, c.states.value["a"]?.syncing)
        }

    @Test
    fun `a lost response for a write the server applied keeps the switch and says nothing`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false), lostReplyIds = setOf("a"))
            val c = coordinator(server)
            val events = CopyOnWriteArrayList<PauseEvent>()
            val collecting = appScope().also { it.launchCollect(c.events, events) }
            c.setPaused("a", true)
            advanceUntilIdle()
            collecting.cancel()
            assertEquals(PauseUiState(desired = true, confirmed = true, syncing = false), c.states.value["a"])
            assertTrue(events.isEmpty())
        }

    @Test
    fun `a write whose reply and read back were both lost is asked about again, and the switch follows`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false), lostReplyIds = setOf("a"), readFails = true)
            val c = coordinator(server)

            c.setPaused("a", true)
            delay(300)
            assertEquals(false, c.states.value["a"]?.desired, "not confirmed yet, so the switch has snapped back")

            server.readFails = false
            advanceUntilIdle()

            assertEquals(true, c.states.value["a"]?.desired)
            assertEquals(true, c.states.value["a"]?.confirmed)
            assertEquals(1, server.sent.size, "asked, not sent again")
        }

    @Test
    fun `when the server cannot be read either, the last tap is sent again`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false), lostReplyIds = setOf("a"), readFails = true)
            val c = coordinator(server)
            c.setPaused("a", true)
            delay(10)
            c.setPaused("a", false)
            advanceUntilIdle()
            assertEquals(listOf("a" to true, "a" to false), server.sent.toList())
            assertEquals(false, server.paused["a"])
            assertEquals(false, c.states.value["a"]?.desired)
        }

    @Test
    fun `a switch left unverified takes the server value as soon as one arrives`() =
        runTest {
            val cache = SubscriptionCache().apply { put(model("a", paused = false)) }
            val server = FakeServer(initial = mapOf("a" to false), lostReplyIds = setOf("a"), readFails = true)
            val c = coordinator(server, cache)
            c.setPaused("a", true)
            advanceUntilIdle()
            assertEquals(false, c.states.value["a"]?.desired, "not confirmed, so the switch snaps back")

            cache.put(server.copyOf("a")) // the next list refresh
            advanceUntilIdle()

            assertEquals(true, c.states.value["a"]?.desired)
            assertEquals(true, c.states.value["a"]?.confirmed)
        }

    @Test
    fun `two subscriptions do not wait for each other`() =
        runTest {
            val server = FakeServer(latency = 100, initial = mapOf("a" to false, "b" to false))
            val c = coordinator(server)
            c.setPaused("a", true)
            c.setPaused("b", true)
            advanceTimeBy(101)
            assertEquals(true, c.states.value["a"]?.confirmed)
            assertEquals(true, c.states.value["b"]?.confirmed, "b was not queued behind a")
            assertEquals(2, server.sent.size)
        }

    @Test
    fun `a failing id does not disturb another`() =
        runTest {
            val server = FakeServer(initial = mapOf("a" to false, "b" to false), failIds = setOf("a"))
            val c = coordinator(server)
            c.setPaused("a", true)
            c.setPaused("b", true)
            advanceUntilIdle()
            assertEquals(false, c.states.value["a"]?.desired)
            assertEquals(true, c.states.value["b"]?.confirmed)
        }

    @Test
    fun `the cache decides what is already confirmed`() =
        runTest {
            val cache = SubscriptionCache().apply { put(model("a", paused = true)) }
            val server = FakeServer()
            val c = coordinator(server, cache)
            c.setPaused("a", true)
            advanceUntilIdle()
            assertEquals(0, server.sent.size, "already paused on the server")
        }

    @Test
    fun `success updates the shared cache`() =
        runTest {
            val cache = SubscriptionCache().apply { put(model("a", paused = false)) }
            val c = coordinator(FakeServer(initial = mapOf("a" to false)), cache)
            c.setPaused("a", true)
            advanceUntilIdle()
            assertEquals(true, cache["a"]?.isPaused)
        }

    @Test
    fun `a server that ignores the request does not loop forever`() =
        runTest {
            var calls = 0
            val stubborn =
                object : PauseSender {
                    override suspend fun send(
                        id: String,
                        paused: Boolean,
                    ) = calls++.let { Outcome.Success(model(id, paused = false, updatedAt = "2026-10-24T00:00:%02dZ".format(calls))) }

                    override suspend fun read(id: String) = Outcome.Success(model(id))
                }
            val c = PauseCoordinator(stubborn, SubscriptionCache(), appScope())
            c.setPaused("a", true)
            advanceUntilIdle()
            assertEquals(1, calls)
            assertEquals(PauseUiState(desired = false, confirmed = false, syncing = false), c.states.value["a"])
        }
}

private fun kotlinx.coroutines.CoroutineScope.launchCollect(
    flow: kotlinx.coroutines.flow.Flow<PauseEvent>,
    into: MutableList<PauseEvent>,
) {
    launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { flow.collect { e -> into += e } }
}
