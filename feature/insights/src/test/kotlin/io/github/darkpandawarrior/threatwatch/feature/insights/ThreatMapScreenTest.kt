package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.darkpandawarrior.threatwatch.core.domain.map.WorldAtlas
import io.github.darkpandawarrior.threatwatch.core.domain.map.countryHeat
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.uitest.captureScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.feature.insights.map.Camera
import io.github.darkpandawarrior.threatwatch.feature.insights.map.MapFrame
import io.github.darkpandawarrior.threatwatch.feature.insights.map.countryTapped
import java.time.Duration
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A week of stories: who is targeted, in which section, and how long ago. */
internal fun mapStories(): List<Story> {
    val rows =
        listOf(
            Triple("India", "Ransomware Activity", 9),
            Triple("United States", "Notable Vulnerabilities", 7),
            Triple("Germany", "Incidents and Breaches", 4),
            Triple("Japan", "Geopolitical / Nation-State Watch", 4),
            Triple("Brazil", "Law Enforcement & Takedowns", 3),
            Triple("Australia", "General Threat Activity", 3),
            Triple("United Kingdom", "Third-Party / Supply Chain Risk", 2),
            Triple("Singapore", "Ransomware Activity", 2),
            Triple("Canada", "Incidents and Breaches", 1),
        )
    var n = 0
    return rows.flatMap { (country, section, count) ->
        List(count) {
            val i = n++
            named("m$i", actors = listOf(if (i % 3 == 0) "Qilin" else "Akira"), malware = listOf("LockBit 3.0"), countries = listOf(country))
                .copy(
                    sectionLabel = section,
                    title = if (i == 0) "Ransomware attack halts production at $country manufacturer" else "Story $i on $country",
                    cves = if (i == 1) listOf("CVE-2026-31337") else emptyList(),
                    publishedAt = NOW - Duration.ofHours(1 + i * 4L),
                )
        }
    }
}

internal fun mapState(
    stories: List<Story> = mapStories(),
    current: Half = Half.Loaded(sample(stories)),
    window: RadarWindow = RadarWindow.Week,
) = RadarState(window = window, from = NOW - window.length, to = NOW, current = current)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class ThreatMapScreenTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun show(
        state: RadarState = mapState(),
        actions: RadarActions = RadarActions(),
    ) = rule.setScreen { RadarHome(state, zone, actions) }.also { rule.waitForIdle() }

    private fun scrollTo(text: String) = rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text))

    private fun assertShown(text: String) {
        scrollTo(text)
        rule.onNodeWithText(text).assertExists()
    }

    @Test
    fun theMapSaysItsNumbersInWords() {
        show()
        rule
            .onNodeWithContentDescription(
                "World map. 9 countries are named as targets. Most: India, 9 stories, United States, 7 stories, Germany, 4 stories.",
            ).assertExists()
        assertShown("Ransomware attack halts production at India manufacturer")
        assertShown("TARGETED COUNTRIES")
        assertShown("Singapore")
    }

    @Test
    fun aCountryChosenInTheListIsMarkedChosen() {
        show()
        scrollTo("Brazil")
        rule.onNodeWithText("Brazil").performClick()
        rule.onNodeWithText("Brazil").assertIsSelected()
    }

    @Test
    fun theRadarIsOneTapAway() {
        show()
        rule.onNodeWithText("Radar").performClick()
        assertShown("NEW OR UP")
        rule.onNodeWithText("Map").performClick()
        assertShown("TARGETED COUNTRIES")
    }

    @Test
    fun aPartOfTheWindowSaysSo() {
        show(mapState(current = Half.Loaded(sample(mapStories(), serverCount = 340))))
        assertShown("The map counts the newest 35 of 340 stories, so it shows less than happened early in the window.")
    }

    @Test
    fun aNameWithNoPositionIsListedWithANote() {
        show(mapState(listOf(named("x", countries = listOf("Europe")))))
        assertShown("No position on the map for this name.")
    }

    @Test
    fun tapsFindTheCountryUnderTheFinger() {
        val heat = countryHeat(mapStories())
        val frame = MapFrame(Size(1800f, 1000f), Camera.WORLD)

        fun at(
            longitude: Float,
            latitude: Float,
        ): Offset = frame.toScreen(WorldAtlas.project(longitude, latitude))

        assertEquals("India", countryTapped(frame, at(78f, 22f), heat, 24f)?.name)
        assertEquals("United States", countryTapped(frame, at(-110f, 40f), heat, 24f)?.name)
        assertEquals("Singapore", countryTapped(frame, at(103.82f, 1.37f), heat, 24f)?.name)
        assertNull(countryTapped(frame, at(-35f, 30f), heat, 24f))
    }

    @Test
    fun loadedPictures() {
        val host = show()
        rule.captureVariants(host, "map_content")
    }

    @Test
    fun loadingPicture() {
        show(mapState(current = Half.Loading))
        rule.captureScreen("map_loading_dark")
    }

    @Test
    fun failedPicture() {
        show(mapState(current = Half.Failed).copy(offline = true))
        assertShown("You are offline. The map needs a connection.")
        rule.captureScreen("map_offline_dark")
    }

    @Test
    fun emptyPicture() {
        show(mapState(emptyList()))
        assertShown("No story was published in this window.")
        rule.captureScreen("map_empty_dark")
    }

    @Test
    fun signedOutSaysSo() {
        show(mapState(current = Half.Failed).copy(signedOut = true))
        assertShown("You are signed out. Sign in to load the map.")
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-mdpi")
    fun sidewaysPictures() {
        val host = show()
        rule.captureVariants(host, "map_sideways")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletPicture() {
        show()
        rule.captureScreen("map_tablet_dark")
    }
}
