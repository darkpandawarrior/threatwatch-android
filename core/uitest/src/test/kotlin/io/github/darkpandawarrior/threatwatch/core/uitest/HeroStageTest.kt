package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.CountUpCounter
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.PencilUnderline
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SentinelHero
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class HeroStageTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theHeroStageIsTheOneFullSceneBeforeDuringAndAfterAReaction() {
        rule.mainClock.autoAdvance = false
        var key by mutableIntStateOf(0)
        rule.setContent {
            TestTheme(reduced = false) {
                SentinelHero(remember { mutableFloatStateOf(0.4f) }, DpOffset(28.dp, 48.dp), Modifier.size(393.dp, 232.dp), key)
            }
        }
        rule.mainClock.advanceTimeBy(2_000)
        assertEquals(1, rule.sketchCount("sketch:full"))
        key++
        rule.mainClock.advanceTimeBy(1_500)
        assertEquals(1, rule.sketchCount("sketch:full"), "mid reaction")
        rule.mainClock.advanceTimeBy(5_000)
        assertEquals(1, rule.sketchCount("sketch:full"), "patrol again")
        assertEquals(0, rule.sketchCount("sketch:mini"))
    }

    @Test
    fun theHeroHoldsItsKeyPoseUnderReducedMotion() {
        rule.setContent {
            TestTheme(reduced = true) {
                SentinelHero(remember { mutableFloatStateOf(0f) }, DpOffset(28.dp, 48.dp), Modifier.size(393.dp, 232.dp))
            }
        }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
    }

    @Test
    fun aPencilUnderlineIsAnOrnamentAndNeverSpendsTheSceneBudget() {
        rule.setContent {
            TestTheme {
                Column(Modifier.fillMaxSize()) {
                    Text("Heading")
                    PencilUnderline(key = "test")
                    SentinelHero(remember { mutableFloatStateOf(0f) }, DpOffset(28.dp, 48.dp), Modifier.height(232.dp))
                }
            }
        }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:ornament"))
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
    }

    @Test
    fun theCountUpSettlesOnTheRealNumberAndReportsItself() {
        var counted = false
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TestTheme(reduced = false) { CountUpCounter(80, firstShown = false, onCountedUp = { counted = true }) }
        }
        rule.mainClock.advanceTimeBy(300)
        assertEquals(false, counted, "still counting")
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithContentDescription("80").assertExists()
        assertEquals(true, counted)
    }
}
