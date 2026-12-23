package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskCommand
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskList
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskRegistry
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskSheet
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.LocalAskRegistry
import io.github.darkpandawarrior.threatwatch.core.domain.map.searchCommands
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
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
        )
    private val watching =
        mapState().copy(
            subscriptions =
                listOf(
                    subscription("s1", "India watch", FilterField.TargetCountries, "India"),
                    subscription("s2", "Akira watch", FilterField.Actors, "Akira", paused = true),
                ),
        )

    private val registry = AskRegistry()
    private var open by androidx.compose.runtime.mutableStateOf(false)

    /** The Map tab with the Ask sheet over it, as the app puts them, with nothing but the tab's own rows. */
    private fun openBar(state: RadarState = watching) {
        rule.setScreen {
            androidx.compose.runtime.CompositionLocalProvider(LocalAskRegistry provides registry) {
                RadarHome(state, zone, actions)
                if (open) AskSheet({ words -> searchCommands(registry.commands, words) { "${it.title} ${it.kind}" } }) { open = false }
            }
        }
        reopen()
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
        rule.runOnIdle { open = true }
        rule.waitForIdle()
    }

    @Test
    fun theFieldHasTheKeyboardAsSoonAsTheSheetOpens() {
        openBar()
        rule.onNodeWithTag("command-field").assertIsFocused()
    }

    @Test
    fun itChangesTheWindow() {
        openBar()
        run("24", "Show 24 hours")
        assertEquals(listOf("window Day"), done)
    }

    @Test
    fun aCountryOpensTheMapOnItFromTheRadarView() {
        openBar()
        type("radar")
        rule.onNode(hasText("Radar") and hasText("Map view")).performClick()
        rule.waitForIdle()
        reopen()
        run("brazil", "Brazil")
        rule.onNodeWithText("See stories").assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun enterAndTheKeyboardsGoRunTheFirstRow() {
        openBar()
        type("24 hours")
        rule.onNodeWithTag("command-field").performImeAction()
        rule.waitForIdle()
        reopen()
        type("7 days")
        rule.onNodeWithTag("command-field").performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()
        assertEquals(listOf("window Day", "window Week"), done)
    }

    @Test
    fun barPictures() {
        val commands =
            listOf(
                AskCommand("India", "Country, 9 stories") {},
                AskCommand("Threat map", "Map view") {},
                AskCommand("Pause India watch", "Watch") {},
                AskCommand("Akira", "Actor, 23 stories") {},
                AskCommand("CVE-2026-31337", "CVE, 1 story") {},
            )
        val host = rule.setScreen { androidx.compose.material3.Surface { AskList({ commands }, {}) } }
        rule.waitForIdle()
        rule.captureVariants(host, "map_commands")
    }
}
