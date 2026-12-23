package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.model.ExportFormat
import io.github.darkpandawarrior.threatwatch.core.model.ExportState
import io.github.darkpandawarrior.threatwatch.core.model.ExportSummary
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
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
class ExportSheetTest {
    @get:Rule val rule = createComposeRule()

    private val summary = ExportSummary(included = 12, amber = 3, amberStrict = 1, red = 2, unmarked = 1, unread = 1, loaded = 16, total = 40)

    @Test
    fun saysWhatIsSavedAndWhatIsLeftOut() {
        val picked = mutableListOf<ExportFormat>()
        val host = rule.setScreen { Surface { ExportSheetContent(ExportState.Ready(summary), onPick = { picked += it }, onClose = {}) } }
        rule.waitForIdle()
        rule.onNodeWithText("12 stories will be saved.").assertExists()
        rule.onNodeWithText("Left out: 2 marked TLP:RED.").assertExists()
        rule.onNodeWithText("The list is only partly loaded: 16 of 40 stories. The rest are not in the file.").assertExists()
        rule.captureVariants(host, "export_sheet")

        rule.onNodeWithText("Save as STIX 2.1").performClick()
        assertEquals(listOf(ExportFormat.Stix), picked)
    }

    @Test
    fun nothingToSaveTurnsBothButtonsOff() {
        rule.setScreen { ExportSheetContent(ExportState.Ready(ExportSummary(included = 0, red = 2)), onPick = {}, onClose = {}) }
        rule.onNodeWithText("Save as CSV").assertIsNotEnabled()
        rule.onNodeWithText("Save as STIX 2.1").assertIsNotEnabled()
    }
}
