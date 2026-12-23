package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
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
        assertShown("TARGETED COUNTRIES, WHOLE WINDOW")
        assertShown("Singapore")
    }

    @Test
    fun aCountryChosenInTheListIsMarkedChosen() {
        show()
        scrollTo("Brazil")
        rule.onNodeWithText("Brazil").performClick()
        rule.waitForIdle()
        // The list went back to the map; the row is still the chosen one.
        scrollTo("Brazil")
        rule.onNode(hasText("Brazil") and hasClickAction()).assertIsSelected()
    }

    @Test
    fun aCountrysCardSaysWhatItHoldsAndItsButtonsHandItOver() {
        val asked = mutableListOf<String>()
        show(
            actions =
                RadarActions(
                    onSeeCountry = { asked += "see ${it.spellings}" },
                    onWatchCountry = { asked += "watch ${it.spellings}" },
                ),
        )
        scrollTo("India")
        rule.onNodeWithText("India").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("9 stories in the last 7 days name it as a target.").assertExists()
        rule.onNodeWithText("Mostly Ransomware Activity.").assertExists()
        rule.onNodeWithText("See stories").performClick()
        rule.onNodeWithText("Watch").performClick()
        assertEquals(listOf("see [India]", "watch [India]"), asked)

        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("See stories").assertDoesNotExist()
    }

    @Test
    fun cardPictures() {
        val host = show()
        scrollTo("India")
        rule.onNodeWithText("India").performClick()
        rule.waitForIdle()
        rule.captureVariants(host, "map_country")
    }

    private fun scrub(to: Float) {
        rule.onNodeWithTag("time-bar").performSemanticsAction(SemanticsActions.SetProgress) { it(to) }
        rule.waitForIdle()
    }

    @Test
    fun theTimeBarTakesTheNumbersAndTheDateBack() {
        show()
        scrub(0.5f)
        // Half a week back from 22 Dec 14:00 IST, to the hour.
        rule.onNodeWithText("Up to 19 Dec, 02:00 IST").assertExists()
        rule.onNodeWithContentDescription("World map with no country marked.").assertDoesNotExist()
        rule.onNodeWithText("Ransomware attack halts production at India manufacturer").assertDoesNotExist()
        scrub(0f)
        rule.onNodeWithContentDescription("World map with no country marked.").assertExists()
        scrub(1f)
        rule.onNodeWithText("15 Dec, 14:00 to 22 Dec, 14:00 IST").assertExists()
    }

    @Test
    fun replayRunsFromTheStartToTheEndAndStops() {
        show()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Replay").performClick()
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithContentDescription("World map with no country marked.").assertExists()
        rule.onNodeWithText("Pause").assertExists()

        // Tests run with reduced motion: a day at a time.
        rule.mainClock.advanceTimeBy(10_000)

        rule.onNodeWithText("Replay").assertExists()
        rule.onNodeWithText("15 Dec, 14:00 to 22 Dec, 14:00 IST").assertExists()
    }

    @Test
    fun pausingHoldsTheReplayWhereItIs() {
        show()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Replay").performClick()
        rule.mainClock.advanceTimeBy(2_000)
        rule.onNodeWithText("Pause").performClick()
        rule.mainClock.advanceTimeByFrame()
        val held = "Up to 17 Dec, 14:00 IST"
        rule.onNodeWithText(held).assertExists()
        rule.mainClock.advanceTimeBy(5_000)
        rule.onNodeWithText(held).assertExists()
    }

    @Test
    fun replayPicture() {
        val host = show()
        scrub(0.62f)
        rule.captureVariants(host, "map_replay")
    }

    @Test
    fun theColourKeyIsOneRowAndEveryNameOnItCanBeReached() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        val last = "Third-Party / Supply Chain Risk"
        val onTheKey = hasText(last) and hasAnyAncestor(hasTestTag("colour-key"))
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasTestTag("colour-key"))
        val row = rule.onNodeWithTag("colour-key").getUnclippedBoundsInRoot()
        // One line of large text, not one line for each of the seven names.
        assertTrue("the key is ${row.bottom - row.top} high", row.bottom - row.top < 48.dp)
        rule.onNode(onTheKey).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theRadarIsOneTapAway() {
        show()
        rule.onNodeWithText("Radar").performClick()
        assertShown("NEW OR UP")
        rule.onNodeWithText("Map").performClick()
        assertShown("TARGETED COUNTRIES, WHOLE WINDOW")
    }

    @Test
    fun aPartOfTheWindowSaysSo() {
        show(mapState(current = Half.Loaded(sample(mapStories(), serverCount = 340))))
        assertShown("The map counts the newest 35 of 340 stories, so it shows less than happened early in the window.")
    }

    @Test
    fun aCountNeverPassesForTheWindowsTotalWhenOnlyItsNewestStoriesWereRead() {
        show(mapState(current = Half.Loaded(sample(mapStories(), serverCount = 340))))
        assertShown("TARGETED COUNTRIES, NEWEST 35 STORIES")
        scrollTo("India")
        rule.onNodeWithText("India").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("9 stories name it as a target, of the newest 35 in the last 7 days.").assertExists()
    }

    @Test
    fun noTargetAmongTheNewestStoriesIsNotSaidOfTheWholeWindow() {
        show(mapState(current = Half.Loaded(sample(quiet("q", 3), serverCount = 340))))
        assertShown("None of the newest 3 stories names a target country.")
    }

    @Test
    fun aCountrysCardStaysOpenWhenANewerStorySpellsItAnotherWay() {
        val old = named("old", countries = listOf("USA")).copy(publishedAt = NOW - Duration.ofHours(5))
        var state by mutableStateOf(mapState(listOf(old)))
        rule.setScreen { RadarHome(state, zone, RadarActions()) }
        scrollTo("USA")
        rule.onNodeWithText("USA").performClick()
        rule.waitForIdle()

        state = mapState(listOf(old, named("new", countries = listOf("United States")).copy(publishedAt = NOW - Duration.ofHours(1))))
        rule.waitForIdle()
        rule.onNodeWithText("2 stories in the last 7 days name it as a target.").assertExists()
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
