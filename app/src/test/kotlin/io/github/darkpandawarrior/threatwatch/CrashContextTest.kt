package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.install.InstallIdSource
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CrashContextTest {
    private class Reporter : ErrorReporter {
        val keys = mutableMapOf<String, String>()
        val writes = mutableListOf<Pair<String, String>>()
        var user: String? = null

        override fun recordNonFatal(throwable: Throwable, keys: Map<String, String>) = Unit

        override fun setKey(key: String, value: String) {
            keys[key] = value
            writes += key to value
        }

        override fun setUserId(id: String) { user = id }
    }

    private val sub = "8127922c-a1f5-47c1-ac3e-9886058a9dce"

    @Test
    fun `screen names come from the route, with or without arguments`() {
        assertEquals("FeedRoute", screenName("io.github.darkpandawarrior.threatwatch.feature.feed.FeedRoute"))
        assertEquals("SubscriptionDetailRoute", screenName("io.github.x.SubscriptionDetailRoute/{id}"))
        assertEquals("StoryRoute", screenName("io.github.x.StoryRoute?subscriptionId={subscriptionId}&title={title}"))
        assertNull(screenName(null))
        assertNull(screenName(""))
    }

    @Test
    fun `the subscription id is taken only from routes that carry one, and only if it is a uuid`() {
        assertEquals(sub, subscriptionIdFor("SubscriptionDetailRoute") { if (it == "id") sub else null })
        assertEquals(sub, subscriptionIdFor("AlertsRoute") { if (it == "subscriptionId") sub.uppercase() else null })
        assertNull(subscriptionIdFor("FeedRoute") { sub })
        assertNull(subscriptionIdFor("SubscriptionDetailRoute") { "Qilin watch for Acme Corp" })
        assertNull(subscriptionIdFor("StoryRoute") { null })
    }

    @Test
    fun `leaving a subscription screen clears the key instead of leaving a stale id`() =
        runTest {
            val reporter = Reporter()
            val ctx = CrashContext(reporter, RequestLog(), InstallIdSource { "i" }, backgroundScope)
            ctx.onDestination("x.SubscriptionDetailRoute/{id}") { sub }
            assertEquals(sub, reporter.keys["subscription_id"])
            assertEquals("SubscriptionDetailRoute", reporter.keys["screen"])
            ctx.onDestination("x.FeedRoute") { null }
            assertEquals("none", reporter.keys["subscription_id"])
            assertEquals("FeedRoute", reporter.keys["screen"])
        }

    @Test
    fun `last http status is written on every response, the backend key once, and the user id is the install id`() =
        runTest {
            val reporter = Reporter()
            val log = RequestLog()
            val scope = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler))
            CrashContext(reporter, log, InstallIdSource { "install-1" }, scope).start(backend = "fake")
            assertEquals("fake", reporter.keys["backend"])
            assertEquals("install-1", reporter.user)
            log.record(LoggedRequest(1, "GET", "u", 200, 1, null))
            assertEquals("200", reporter.keys["last_http_status"])
            log.record(LoggedRequest(2, "GET", "u", 503, 1, null))
            assertEquals("503", reporter.keys["last_http_status"])
        }
}
