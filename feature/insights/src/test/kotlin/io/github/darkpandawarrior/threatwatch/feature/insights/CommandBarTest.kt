package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.feature.insights.map.Command
import io.github.darkpandawarrior.threatwatch.feature.insights.map.CommandList
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class CommandBarTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("Asia/Kolkata")
    private val done = mutableListOf<String>()
    private val actions =
        RadarActions(
            onWindow = { done += "window $it" },
            onOpenValue = { field, name -> done += "open $field $name" },
            onOpenSubscription = { done += "subscription $it" },
            onSetPaused = { id, paused -> done += "pause $id $paused" },
            onPauseFailureShown = { done += "shown $it" },
            onGoTo = { done += "go $it" },
        )
    private val watching =
        mapState().copy(
            subscriptions =
                listOf(
                    subscription("s1", "India watch", FilterField.TargetCountries, "India"),
                    subscription("s2", "Akira watch", FilterField.Actors, "Akira", paused = true),
                ),
        )

    private fun openBar(state: RadarState = watching) {
        rule.setScreen { RadarHome(state, zone, actions) }
        rule.onNodeWithContentDescription("Search and commands").performClick()
        rule.waitForIdle()
    }

    private fun type(words: String) {
        rule.onNodeWithTag("command-field").performTextReplacement(words)
        rule.waitForIdle()
    }

    private fun run(
        words: String,
        row: String,
    ) {
        type(words)
        rule.onNodeWithText(row).performClick()
        rule.waitForIdle()
    }

    private fun reopen() {
        rule.onNodeWithContentDescription("Search and commands").performClick()
        rule.waitForIdle()
    }

    @Test
    fun theFieldHasTheKeyboardAsSoonAsTheBarOpens() {
        openBar()
        rule.onNodeWithTag("command-field").assertIsFocused()
    }

    @Test
    fun itOpensAnActorACveASubscriptionAScreenAndAWindow() {
        openBar()
        run("akira", "Akira")
        reopen()
        run("31337", "CVE-2026-31337")
        reopen()
        run("open india", "Open India watch")
        reopen()
        run("settings", "Settings")
        reopen()
        run("24", "Show 24 hours")
        assertEquals(listOf("open Actor Akira", "open Cve CVE-2026-31337", "subscription s1", "go Settings", "window Day"), done)
    }

    @Test
    fun itPausesAndResumes() {
        openBar()
        run("pause", "Pause India watch")
        rule.onNodeWithText("Pausing India watch").assertExists()
        reopen()
        run("resume", "Resume Akira watch")
        assertEquals(listOf("pause s1 true", "pause s2 false"), done)
    }

    @Test
    fun aRefusedPauseIsSaidOnce() {
        val state = androidx.compose.runtime.mutableStateOf(watching)
        rule.setScreen { RadarHome(state.value, zone, actions) }
        rule.onNodeWithContentDescription("Search and commands").performClick()
        run("pause", "Pause India watch")
        state.value =
            watching.copy(pauses = mapOf("s1" to PauseUiState(false, false, false, lastError = DataError.Network.Unknown)))
        rule.waitForIdle()
        rule.onNodeWithText("India watch could not be changed. Try it from Subscriptions.").assertExists()
        assertEquals(listOf("pause s1 true", "shown s1"), done)
    }

    @Test
    fun aCountryOpensTheMapOnItFromTheRadarView() {
        openBar()
        type("radar")
        rule.onNode(hasText("Radar") and hasText("Go to")).performClick()
        rule.waitForIdle()
        reopen()
        run("brazil", "Brazil")
        rule.onNodeWithText("See stories").assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun enterAndTheKeyboardsGoRunTheFirstRow() {
        openBar()
        type("feed")
        rule.onNodeWithTag("command-field").performImeAction()
        rule.waitForIdle()
        reopen()
        type("new sub")
        rule.onNodeWithTag("command-field").performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()
        assertEquals(listOf("go Feed", "go NewSubscription"), done)
    }

    @Test
    fun aCveNoStoryNamesCanStillBeOpenedAndNonsenseFindsNothing() {
        openBar()
        type("zzzz")
        rule.onNodeWithText("Nothing matches.").assertExists()
        run("cve-2026-99999", "Stories about CVE-2026-99999")
        assertEquals(listOf("open ${EntityField.Cve} CVE-2026-99999"), done)
    }

    @Test
    fun barPictures() {
        val commands =
            listOf(
                Command("India", "Country, 9 stories") {},
                Command("Threat map", "Go to") {},
                Command("Pause India watch", "Subscription") {},
                Command("Akira", "Actor, 23 stories") {},
                Command("CVE-2026-31337", "CVE, 1 story") {},
            )
        val host = rule.setScreen { androidx.compose.material3.Surface { CommandList(commands, {}, {}) } }
        rule.waitForIdle()
        rule.captureVariants(host, "map_commands")
    }
}
