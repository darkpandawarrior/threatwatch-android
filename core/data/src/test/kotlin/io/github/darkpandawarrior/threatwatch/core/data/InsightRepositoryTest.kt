package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.subscription.ApiHarness
import io.github.darkpandawarrior.threatwatch.core.data.subscription.cardJson
import io.github.darkpandawarrior.threatwatch.core.data.subscription.pageJson
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.util.concurrent.TimeUnit

class InsightRepositoryTest {
    private val harness = ApiHarness()
    private val repository = InsightRepositoryImpl(harness.api, NoOpErrorReporter)
    private val from = Instant.parse("2026-12-15T03:30:00Z")
    private val to = Instant.parse("2026-12-22T03:30:00Z")

    @After
    fun close() = harness.close()

    private val filters =
        SubscriptionFilters()
            .with(FilterField.Actors, listOf("Akira"))
            .with(FilterField.RansomwareFamilies, listOf("LockBit 3.0"))
            .with(FilterField.Categories, listOf("ransomware_activity"))

    @Test
    fun `one request for up to fifty cards under the feed's parameter names, with the server's total`() =
        runTest {
            harness.enqueue(pageJson(listOf(cardJson("a")), hasNext = true).replace("\"count\":1", "\"count\":51"))

            val sample = (repository.cardsIn(filters, from, to) as Outcome.Success).value

            assertEquals(listOf("a"), sample.cards.map { it.activityKey })
            assertEquals(51, sample.serverCount)
            val url = checkNotNull(harness.server.takeRequest(5, TimeUnit.SECONDS)).requestUrl!!
            assertEquals("50", url.queryParameter("limit"))
            assertEquals("0", url.queryParameter("offset"))
            assertEquals("false", url.queryParameter("is_expand"))
            assertEquals(listOf("Akira"), url.queryParameterValues("actor_names"))
            assertEquals(listOf("LockBit 3.0"), url.queryParameterValues("malware"))
            assertEquals(listOf("ransomware_activity"), url.queryParameterValues("section_key"))
            assertEquals("2026-12-15T03:30:00Z", url.queryParameter("published_from"))
            assertEquals("2026-12-22T03:30:00Z", url.queryParameter("published_to"))
            assertEquals(1, harness.server.requestCount)
        }

    @Test
    fun `a server error is a typed failure`() =
        runTest {
            harness.enqueue("{}", code = 500)
            assertEquals(Outcome.Failure(DataError.Network.Server(500)), repository.cardsIn(filters, from, to))
        }
}
