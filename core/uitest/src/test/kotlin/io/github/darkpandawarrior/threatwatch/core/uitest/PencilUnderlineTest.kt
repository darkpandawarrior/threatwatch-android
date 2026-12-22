package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.BugHunt
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.PencilUnderline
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
class PencilUnderlineTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun aPencilUnderlineIsAnOrnamentAndNeverSpendsTheSceneBudget() {
        rule.setContent {
            TestTheme {
                Column(Modifier.fillMaxSize()) {
                    Text("Heading")
                    PencilUnderline(key = "test")
                    BugHunt()
                }
            }
        }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:ornament"))
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
    }
}
