package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeSeed
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** The whole journey through the real activity, view models and in-process backend: a name is followed, watched and alerted on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h1600dp-mdpi")
class JourneyTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private lateinit var activity: ActivityController<MainActivity>

    @Before
    fun setUp() {
        // Still sketches, so the test clock can go idle.
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen("Feed")
            }
        }
        activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        await(hasText("Subscriptions"))
        // The cold start sketch covers the app and takes the first tap.
        rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
    }

    @After
    fun close() {
        shadowOf(Looper.getMainLooper()).idle()
        activity.close()
    }

    @Test
    fun `a name is followed, watched and then opened from its alert, with Back returning each step`() {
        openSeededStory()

        // Story chip to the filtered list, and Back to the story.
        tap(chip("LockBit"))
        await(WATCH)
        back()
        await(chip("LockBit"))

        // Watch from the list: the editor comes filled in, and saving lands on the new subscription.
        tap(chip("LockBit"))
        tap(WATCH)
        await(hasText("New subscription"))
        rule.onNode(hasSetTextAction()).assertTextContains("LockBit")
        tap(hasText("Create subscription") and hasClickAction())
        await(DETAIL)

        // The notification for the seeded window, tapped while the app is open.
        openAlert()
        tap(hasText(STORY) and hasClickAction())
        await(hasText("Fits \"Incident alert\": Category Incidents and Breaches"))

        back()
        await(OPEN_SUBSCRIPTION)
        back()
        await(DETAIL)
        // Saving replaced the editor, so this Back is the list Watch was tapped on.
        back()
        await(WATCH)
    }

    @Test
    fun `an alert tapped over an unsaved draft leaves the draft, which still asks before it is dropped`() {
        // An alert already below the editor is what a second tap would otherwise clear away, draft and all.
        openAlert()
        tap(hasText(STORY) and hasClickAction())
        tap(chip("LockBit"))
        tap(WATCH)
        await(hasText("New subscription"))
        rule.onNode(hasSetTextAction()).performTextReplacement("LockBit everywhere")

        openAlert()
        back()

        await(hasText("LockBit everywhere"))
        back()
        await(hasText("Discard changes?"))
        tap(hasText("Keep editing"))
        rule.onNode(hasSetTextAction()).assertTextContains("LockBit everywhere")
        back()
        tap(hasText("Discard"))
        await(WATCH)
    }

    /** The feed, the subscription matches and the alert's list each pass their own lambda, so the feed's is pressed here. */
    @Test
    fun `two taps on a card open one story, and one Back leaves it`() {
        activity.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/search")))
        searchFor("regional hospital network")
        val card = hasText(STORY) and hasClickAction()
        await(card)
        val open = rule.onAllNodes(card).onFirst().fetchSemanticsNode().config[SemanticsActions.OnClick].action!!

        rule.runOnUiThread {
            open()
            open()
        }
        await(chip("LockBit"))
        back()

        await(card)
    }

    /** The seeded window's first story, found by searching as the feed pages by age. */
    private fun openSeededStory() {
        activity.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/search")))
        searchFor("regional hospital network")
        tap(hasText(STORY) and hasClickAction())
        await(chip("LockBit"))
    }

    private fun searchFor(text: String) {
        // The expanded bar draws a second input over the collapsed one.
        rule.waitUntil("the open search bar", TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2
        }
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput(text)
    }

    private fun openAlert() {
        val target = AlertTarget(FakeSeed.SUBSCRIPTION_ID, FakeSeed.WINDOW_ID)
        activity.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse(AlertLinks.uri(target).toString())).setClass(app, MainActivity::class.java))
        await(OPEN_SUBSCRIPTION)
        await(hasText("Incident alert"))
    }

    /** A name chip, by the action TalkBack announces for it. */
    private fun chip(name: String) =
        SemanticsMatcher("chip for $name") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show stories about $name" }

    /** Waits on the wall clock: the backend answers on its own threads, after its latency. */
    private fun await(matcher: SemanticsMatcher) =
        rule.waitUntil("${matcher.description} on screen", TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }

    private fun tap(matcher: SemanticsMatcher) {
        await(matcher)
        val node = rule.onAllNodes(matcher).onFirst()
        // Fails for a node outside any scrolling parent, which is then already on screen.
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    /** The system Back, so a screen that holds it (the unsaved draft) is exercised too. */
    private fun back() {
        rule.runOnUiThread { activity.get().onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private companion object {
        const val TIMEOUT = 20_000L
        const val SPLASH_OVER_MS = 4_000L
        const val STORY = "Ransomware group claims breach of regional hospital network"
        val WATCH = hasContentDescription("Watch")
        val DETAIL = hasContentDescription("Edit subscription")
        val OPEN_SUBSCRIPTION = hasText("Open subscription")
    }
}
