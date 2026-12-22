package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.subscription.WireFormatException
import io.github.darkpandawarrior.threatwatch.core.data.subscription.toModel
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.PushWindow
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchJson
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.WindowMatchesDto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * What the app does with a server that sends more, or less, than it did: nulls, a field added later and a value
 * no version of the app knows. Each payload is decoded with the app's own JSON settings and mapped to the model.
 */
class WireContractTest {
    private val json = ThreatWatchJson
    private val at = "2026-01-05T10:00:00Z"

    @Test
    fun `a story with nulls, a new field and an unknown TLP label`() {
        val story =
            json.decodeFromString<StoryDto>(
                """{"activity_key":"k:1","title":"A headline","section_label":"A section","published_ts":"$at",
                "summary":null,"source":null,"source_url":null,"tlp":"PURPLE","is_ransomware":null,"malware":null,
                "icounter_observation":null,"at_a_glance":null,"how_the_attack_works":null,"read_time_minutes":null,
                "added_later":{"nested":[1,2]}}""",
            ).toModel()

        assertEquals(
            Story(
                activityKey = "k:1",
                title = "A headline",
                summary = "",
                source = "",
                sourceUrl = null,
                tlp = Tlp.Unknown,
                isRansomware = false,
                actorNames = emptyList(),
                sectionLabel = "A section",
                malware = emptyList(),
                tools = emptyList(),
                techniques = emptyList(),
                cves = emptyList(),
                vendors = emptyList(),
                products = emptyList(),
                targetSectors = emptyList(),
                targetCountries = emptyList(),
                publishedAt = Instant.parse(at),
                analystObservation = null,
                atAGlance = "",
                howTheAttackWorks = null,
                readTimeMinutes = 0,
            ),
            story,
        )
    }

    private fun subscriptionJson(cadence: String) =
        """{"id":"s-1","name":"A list","categories":null,"cadence":"$cadence","cadence_minute":null,"cadence_time":null,
        "timezone":null,"next_fire_at":null,"is_paused":null,"created_at":"$at","updated_at":"$at","added_later":true}"""

    @Test
    fun `a subscription with nulls and a new field`() {
        val subscription = json.decodeFromString<SubscriptionDto>(subscriptionJson("realtime")).toModel()

        assertEquals(
            Subscription(
                id = "s-1",
                name = "A list",
                filters = SubscriptionFilters(),
                cadence = Cadence.Realtime,
                timezone = ZoneId.of("UTC"),
                nextFireAt = null,
                isPaused = false,
                createdAt = Instant.parse(at),
                updatedAt = Instant.parse(at),
            ),
            subscription,
        )
    }

    /** There is no honest schedule to show for it, so it fails as a changed contract and is not guessed. */
    @Test
    fun `an unknown cadence is reported as a changed contract`() {
        val dto = json.decodeFromString<SubscriptionDto>(subscriptionJson("fortnightly"))

        // A SerializationException is what the network layer files as "the contract moved".
        val failure: Exception = assertThrows(WireFormatException::class.java) { dto.toModel() }

        assertTrue(failure is SerializationException)
    }

    @Test
    fun `a window with a new field and a story card with nulls`() {
        val page =
            json.decodeFromString<WindowMatchesDto>(
                """{"count":1,"page":1,"size":20,"total_pages":1,"limit":20,"offset":0,"has_next":false,"has_previous":false,
                "window":{"id":"w-1","window_start_at":"$at","window_end_at":"2026-01-05T16:00:00+05:30","matched_count":1,
                "sent_at":"$at","added_later":"x"},
                "items":[{"activity_key":"k:1","title":"A headline","section_label":"A section","published_ts":"$at",
                "at_a_glance":null,"read_time_minutes":null,"added_later":1}],"added_later":[]}""",
            )

        assertEquals(
            PushWindow("w-1", Instant.parse(at), Instant.parse("2026-01-05T10:30:00Z"), 1, Instant.parse(at)),
            page.window.toModel(),
        )
        val card = page.items.single().toModel()
        assertEquals("" to 0, card.atAGlance to card.readTimeMinutes)
    }
}
