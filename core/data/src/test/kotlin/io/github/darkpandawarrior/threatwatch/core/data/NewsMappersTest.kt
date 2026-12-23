package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.dto.SectionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.Instant

class NewsMappersTest {
    @Test
    fun `timestamps parse with Z, with an offset, and fall back to the epoch`() {
        assertEquals(Instant.parse("2026-12-20T10:00:00Z"), parseInstant("2026-12-20T10:00:00Z"))
        assertEquals(Instant.parse("2026-12-20T04:30:00Z"), parseInstant("2026-12-20T10:00:00+05:30"))
        assertEquals(Instant.EPOCH, parseInstant("yesterday"))
    }

    @Test
    fun `a card with missing optionals maps to safe defaults`() {
        val card = cardDto(1).copy(atAGlance = null, readTimeMinutes = null).toModel()
        assertEquals("", card.atAGlance)
        assertEquals(0, card.readTimeMinutes)
        assertEquals("Ransomware", card.sectionLabel)
    }

    @Test
    fun `a story parses its TLP and drops blank optionals`() {
        val dto =
            StoryDto(
                activityKey = "k",
                title = "t",
                tlp = "AMBER+STRICT",
                sectionLabel = "Vulns",
                publishedTs = "2026-12-20T10:00:00Z",
                sourceUrl = " ",
                analystObservation = "",
                cves = listOf("CVE-2026-0001"),
            )
        val story = dto.toModel()
        assertEquals(Tlp.AmberStrict, story.tlp)
        assertNull(story.sourceUrl)
        assertNull(story.analystObservation)
        assertEquals(listOf("CVE-2026-0001"), story.cves)
        assertEquals(Tlp.Unknown, dto.copy(tlp = null).toModel().tlp)
    }

    @Test
    fun `a title cannot be made to read in another order, and right to left letters are left alone`() {
        val trick = "Invoice \u202Egpj.exe"
        val arabic = "\u062A\u0642\u0631\u064A\u0631 2026"

        assertEquals("Invoice gpj.exe", cardDto(1).copy(title = trick).toModel().title)
        assertEquals("Invoice gpj.exe", cardDto(1).copy(title = "\u2067Invoice gpj.exe\u2069").toModel().title)
        assertEquals(arabic, cardDto(1).copy(title = arabic).toModel().title)
        assertEquals("ab", cardDto(1).copy(title = "a\u200E\u200F\u061Cb").toModel().title)
        assertEquals("News", cardDto(1).copy(sectionLabel = "\u202ENews").toModel().sectionLabel)
    }

    @Test
    fun `network errors map to the domain error set`() {
        assertEquals(DataError.Network.Unauthorized, NetworkError.Unauthorized.toDataError())
        assertEquals(DataError.NotFound, NetworkError.Client(404, null).toDataError())
        assertEquals(DataError.Validation("q", "bad"), NetworkError.Client(422, "bad", "q").toDataError())
        assertEquals(DataError.Network.Server(502), NetworkError.Server(502).toDataError())
        assertEquals(DataError.Network.Unknown, NetworkError.Serialization("x").toDataError())
    }

    @Test
    fun `a timeout or a rate limit answered by the server is transient, a refusal is not`() {
        assertEquals(DataError.Network.Server(408), NetworkError.Client(408, null).toDataError())
        assertEquals(DataError.Network.Server(429), NetworkError.Client(429, "slow down").toDataError())
        assertEquals(DataError.Validation(null, "HTTP 403"), NetworkError.Client(403, null).toDataError())
    }
}
