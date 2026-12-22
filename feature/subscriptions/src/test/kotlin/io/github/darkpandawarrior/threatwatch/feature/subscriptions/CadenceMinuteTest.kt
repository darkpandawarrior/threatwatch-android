package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/** The minute slider: the minute the form holds is the one the thumb is on, for all sixty. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class CadenceMinuteTest {
    @get:Rule val rule = createComposeRule()

    private var minute by mutableStateOf(0)
    private val chosen = mutableSetOf<Int>()

    private val slider = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    private var width by mutableStateOf(361)

    private fun show() {
        rule.setScreen {
            CadenceEditor(
                SubscriptionDraft(name = "x", cadenceKind = CadenceKind.Hourly, minute = minute),
                CadenceActions({}, {
                    minute = it
                    chosen += it
                }, {}, {}, {}, {}),
                Modifier.width(width.dp),
            )
        }
        rule.waitForIdle()
    }

    private fun progress(): ProgressBarRangeInfo = rule.onNode(slider).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]

    /** What TalkBack's volume keys and swipes do: one step from where the slider says it is. */
    private fun step(by: Int) {
        val next = progress().current + by
        rule.onNode(slider).performSemanticsAction(SemanticsActions.SetProgress) { it(next) }
        rule.waitForIdle()
    }

    @Test
    fun `stepping up and down reaches every minute`() {
        show()
        for (expected in 1..59) {
            step(+1)
            assertEquals(expected, minute, "stepping up")
        }
        for (expected in 58 downTo 0) {
            step(-1)
            assertEquals(expected, minute, "stepping down")
        }
    }

    /** Phone widths differ, and with them which float each touch turns into, so several are tried. */
    @Test
    fun `touching along the track chooses every minute on narrow and wide phones`() {
        show()
        for (track in listOf(288, 320, 361, 380)) {
            width = track
            minute = 30
            chosen.clear()
            rule.waitForIdle()
            val pixels = rule.onNode(slider).fetchSemanticsNode().size.width
            for (x in 0 until pixels) {
                rule.onNode(slider).performTouchInput {
                    down(Offset(x.toFloat(), centerY))
                    up()
                }
                rule.waitForIdle()
            }
            assertEquals(emptySet(), (0..59).toSet() - chosen, "never chosen on a $track dp track")
        }
    }
}
