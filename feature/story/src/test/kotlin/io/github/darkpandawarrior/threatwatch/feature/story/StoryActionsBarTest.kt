package io.github.darkpandawarrior.threatwatch.feature.story

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class StoryActionsBarTest {
    @get:Rule val rule = createComposeRule()

    private val engine = FakeSpeechEngine()
    private val focus = FakeSpeechFocus()
    private val narrator = StoryNarrator(engine, focus)
    private val clear = story().copy(tlp = Tlp.Clear)

    private fun show(story: Story?) =
        rule.setScreen {
            Surface { StoryActionsBar(story, narrator, Modifier.padding(16.dp)) }
        }

    private val started: Intent? get() = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity

    @Suppress("DEPRECATION")
    private fun sharedText(): String? = started?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.getStringExtra(Intent.EXTRA_TEXT)

    @Test
    fun aClearStoryGoesStraightToTheShareSheetWithoutTheReport() {
        val host = show(clear)
        rule.captureVariants(host, "story_actions_clear")
        rule.onNodeWithText("Listen").assertIsEnabled().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Share").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals("TLP:CLEAR\nTitle k1\nhttps://example.org/k1", sharedText())
    }

    @Test
    fun anUnsafeSourceLinkIsLeftOut() {
        show(clear.copy(tlp = Tlp.Green, sourceUrl = "http://example.org/k1"))
        rule.onNodeWithText("Share").performClick()
        assertEquals("TLP:GREEN\nTitle k1", sharedText())
    }

    @Test
    fun anAmberStoryNamesTheAudienceBeforeSharingAndIsNotReadAloud() {
        val host = show(story())
        rule.onNodeWithText("Listen").assertDoesNotExist()
        // Nothing is said about a button that is not there.
        rule.onNodeWithText("Listen is off", substring = true).assertDoesNotExist()
        rule.captureVariants(host, "story_actions_amber")

        rule.onNodeWithText("Share").performClick()
        rule.onNodeWithText("Share a TLP:AMBER report?").assertIsDisplayed()
        rule.onNodeWithText("and to its clients", substring = true).assertIsDisplayed()
        rule.onNode(isDialog()).captureRoboImage("src/test/screenshots/story_actions_share_confirm.png")
        assertNull(started)
        rule.onNodeWithText("Cancel").performClick()
        assertNull(started)

        rule.onNodeWithText("Share").performClick()
        rule.onAllNodesWithText("Share")[1].performClick()
        assertEquals("TLP:AMBER\nTitle k1\nhttps://example.org/k1", sharedText())
    }

    @Test
    fun amberStrictNamesTheOrganisationOnly() {
        show(story().copy(tlp = Tlp.AmberStrict))
        rule.onNodeWithText("Share").performClick()
        rule.onNodeWithText("Pass it on only within your organisation, to people who need to know.").assertIsDisplayed()
    }

    @Test
    fun aRedStoryCannotBeSharedAndSaysWhy() {
        val host = show(story().copy(tlp = Tlp.Red))
        rule.onNodeWithText("Share").assertIsNotEnabled()
        rule.onNodeWithText("Listen").assertDoesNotExist()
        rule.onNodeWithText("Sharing is off: this report is marked TLP:RED.").assertIsDisplayed()
        rule.captureVariants(host, "story_actions_red")
    }

    @Test
    fun aStoryThatNamesAnActorOffersToWatchThem() {
        val watched = mutableListOf<Watch>()
        rule.setScreen { Surface { StoryActionsBar(inventedStory(), narrator, onWatch = { watched += it }) } }
        rule.onNodeWithText("Watch").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("Qilin"), watched.single().seed?.filters?.get("actors"))
    }

    @Test
    fun aStoryWithNoActorHasNothingToWatch() {
        rule.setScreen { Surface { StoryActionsBar(clear.copy(actorNames = emptyList()), narrator, onWatch = {}) } }
        rule.onNodeWithText("Watch").assertDoesNotExist()
    }

    @Test
    fun theGuardHoldsAShieldOnlyWhereSharingIsOff() {
        var shown by mutableStateOf(story().copy(tlp = Tlp.Red))
        rule.setScreen { Surface { StoryActionsBar(shown, narrator, Modifier.padding(16.dp)) } }
        assertEquals(1, rule.sketchCount("sketch:mini"))
        shown = clear
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:mini"))
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun aShortWindowHasTheReasonAndNoShield() {
        show(story().copy(tlp = Tlp.Red))
        rule.onNodeWithText("Sharing is off: this report is marked TLP:RED.").assertExists()
        assertEquals(0, rule.sketchCount("sketch:mini"))
    }

    @Test
    fun aLoadingStoryOffersNeither() {
        show(null)
        rule.onNodeWithText("Share").assertIsNotEnabled()
        rule.onNodeWithText("Listen").assertIsNotEnabled()
        rule.onNodeWithText("Listen and Share are available once the story has loaded.").assertIsDisplayed()
    }

    @Test
    fun listenOpensThePlayerThatPausesResumesChangesSpeedAndStops() {
        val host = show(clear)
        rule.onNodeWithText("Listen").performClick()
        rule.onNodeWithText("Listen").assertDoesNotExist()
        rule.onNodeWithText("Sentence 1 of", substring = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("Speed 1x").assertIsSelected()
        rule.captureVariants(host, "story_actions_playing")

        rule.onNodeWithContentDescription("Speed 1.5x").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithContentDescription("Speed 1.5x").assertIsSelected()
        assertEquals(1.5f, engine.spoken.last().second)
        rule.onNodeWithText("Pause").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("Play").performClick()
        rule.onNodeWithText("Pause").assertIsDisplayed()
        rule.onNodeWithText("Stop").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("Listen").assertIsEnabled()
        assertEquals(NarrationPhase.Idle, narrator.phase)
    }

    @Test
    fun aMissingOfflineVoiceTurnsListenOffWithTheReason() {
        engine.problem = SpeechProblem.NoOfflineVoice
        val host = show(clear)
        rule.onNodeWithText("Listen").performClick()
        rule.onNodeWithText("Listen").assertIsNotEnabled()
        rule.onNodeWithText("No offline English voice is installed.", substring = true).assertIsDisplayed()
        rule.captureVariants(host, "story_actions_no_voice")
    }

    @Test
    fun leavingTheScreenStopsAndRemovingItReleasesTheEngine() {
        val owner =
            object : LifecycleOwner {
                val registry = LifecycleRegistry.createUnsafe(this)
                override val lifecycle: Lifecycle get() = registry
            }
        owner.registry.currentState = Lifecycle.State.RESUMED
        var onScreen by mutableStateOf(true)
        rule.setScreen {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (onScreen) StoryActionsBar(clear, rememberStoryNarrator("k1") { narrator })
            }
        }
        rule.onNodeWithText("Listen").performClick()
        assertEquals(NarrationPhase.Playing, narrator.phase)

        rule.runOnIdle { owner.registry.currentState = Lifecycle.State.CREATED }
        rule.waitForIdle()
        assertEquals(NarrationPhase.Idle, narrator.phase)
        assertEquals(false, focus.held)
        assertEquals(0, engine.shutdowns)

        onScreen = false
        rule.waitForIdle()
        assertEquals(1, engine.shutdowns)
    }
}
