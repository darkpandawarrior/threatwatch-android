package io.github.darkpandawarrior.threatwatch

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import kotlin.test.assertNotSame

/** What was typed and picked on the real editor, after the process died under it and after a rotation. */
class EditorRestoreTest : RealAppTest("Subscriptions") {
    @Test
    fun `a new subscription's name, filters and schedule come back after process death`() {
        tap(hasContentDescription("Create subscription"))
        await(hasText("New subscription"))
        fillIn()

        val before = activity.get()
        dieAndComeBack()

        assertNotSame(before, activity.get())
        await(hasText("New subscription"))
        assertFilledIn()
    }

    @Test
    fun `changes to a subscription being edited come back after process death`() {
        tap(hasText("Incident alert"))
        tap(hasContentDescription("Edit subscription"))
        await(hasText("Incident alert") and hasSetTextAction())
        fillIn()

        dieAndComeBack()

        await(hasText("Edit subscription"))
        assertFilledIn()
    }

    @Test
    fun `a rotation keeps the form, and the picker that was open over it`() {
        tap(hasContentDescription("Create subscription"))
        await(hasText("New subscription"))
        fillIn()
        openPicker()

        RuntimeEnvironment.setQualifiers("+land")
        activity.recreate()

        await(OPTION)
        closePicker()
        assertFilledIn()
    }

    private fun fillIn() {
        await(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextReplacement(NAME)
        tap(CATEGORY)
        openPicker()
        tap(OPTION)
        closePicker()
        tap(hasText("Weekly") and hasClickAction())
        tap(hasContentDescription("Friday"))
    }

    private fun assertFilledIn() {
        await(hasText(NAME) and hasSetTextAction())
        rule.onNode(hasSetTextAction()).assertTextContains(NAME)
        // The chips come from the server, which a new view model asks again.
        await(CATEGORY)
        rule.onAllNodes(CATEGORY).onFirst().assertIsSelected()
        await(hasText(FAMILY))
        rule.onAllNodes(hasText("Weekly") and hasClickAction()).onFirst().assertIsOn()
        rule.onNode(hasContentDescription("Friday")).assertIsOn()
    }

    /** The "Add" buttons are in field order, the categories being chips of their own. */
    private fun openPicker() {
        await(ADD)
        val at = FilterField.entries.filter { it != FilterField.Categories }.indexOf(FilterField.RansomwareFamilies)
        rule.onAllNodes(ADD)[at].performScrollTo().performClick()
        await(OPTION)
    }

    private fun closePicker() {
        // The dim area above the sheet, which is a button to TalkBack.
        rule.onNode(hasContentDescription("Close sheet")).performSemanticsAction(SemanticsActions.OnClick)
        awaitGone(OPTION)
    }

    private companion object {
        const val NAME = "Night watch"
        const val FAMILY = "LockBit 3.0"
        val ADD = hasText("Add") and hasClickAction()
        /** One the seeded subscription does not have yet, so a tap selects it in both forms. */
        val CATEGORY = hasText("Ransomware Activity") and hasClickAction()

        /** The row in the picker sheet; the chip the form shows for it has the same word and role. */
        val OPTION = hasText(FAMILY) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox) and hasAnyAncestor(isDialog())
    }
}
