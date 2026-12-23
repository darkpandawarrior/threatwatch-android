package io.github.darkpandawarrior.threatwatch

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasTestTag
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeSeed
import org.junit.Test

/** The whole journey through the real activity, view models and in-process backend: a name is followed, watched and alerted on. */
class JourneyTest : RealAppTest("Feed") {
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
        await(hasText("New watch"))
        rule.onNode(hasSetTextAction()).assertTextContains("LockBit")
        tap(hasText("Create watch") and hasClickAction())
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
        await(hasText("New watch"))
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

    /** The brief's search rule through the real app: results come while typing, with nothing pressed. */
    @Test
    fun `stories come up in the sheet while the words are typed`() {
        activity.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/search")))
        await(hasTestTag("command-field"))
        rule.onNodeWithTag("command-field").performTextInput("regional hospital network")

        tap(hasText(STORY) and hasClickAction())
        await(chip("LockBit"))
    }

    /** The seeded window's first story, found by searching as the feed pages by age. */
    private fun openSeededStory() {
        activity.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/search")))
        searchFor("regional hospital network")
        tap(hasText(STORY) and hasClickAction())
        await(chip("LockBit"))
    }

    /** Search is in the Ask sheet, which the Search shortcut opens. */
    private fun searchFor(text: String) {
        await(hasTestTag("command-field"))
        rule.onNodeWithTag("command-field").performTextInput(text)
        tap(hasText("Search the text for \"$text\""))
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

    /** The system Back, so a screen that holds it (the unsaved draft) is exercised too. */
    private fun back() {
        rule.runOnUiThread { activity.get().onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private companion object {
        const val STORY = "Ransomware group claims breach of regional hospital network"
        val WATCH = hasContentDescription("Watch")
        val DETAIL = hasContentDescription("Edit watch")
        val OPEN_SUBSCRIPTION = hasText("Open watch")
    }
}
