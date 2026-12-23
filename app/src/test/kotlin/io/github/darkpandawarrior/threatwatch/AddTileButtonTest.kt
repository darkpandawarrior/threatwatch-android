package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.data.tile.AddTileResult
import io.github.darkpandawarrior.threatwatch.tile.AddTileButton
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AddTileButtonTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createEmptyComposeRule()

    private var asked = 0

    private fun show(answer: AddTileResult) {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            AddTileButton(
                request = { _, onResult ->
                    asked++
                    onResult(answer)
                },
            )
        }
    }

    @Test
    fun `asks the system once and says what it answered`() {
        show(AddTileResult.AlreadyAdded)
        rule.onNodeWithText("Add Quick Settings tile").assert(hasClickAction()).assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("The tile is already in Quick Settings.").assertExists()
        kotlin.test.assertEquals(1, asked)
    }

    @Test
    @Config(sdk = [30])
    fun `before Android 13 there is no button`() {
        show(AddTileResult.Added)
        rule.onNodeWithText("Add Quick Settings tile").assertDoesNotExist()
    }
}
