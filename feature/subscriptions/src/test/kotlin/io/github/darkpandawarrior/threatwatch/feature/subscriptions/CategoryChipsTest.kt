package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** What is saved stays in sight and removable, whatever the options say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class CategoryChipsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val toggled = mutableListOf<String>()
    private val options = MutableStateFlow<OptionsState>(OptionsState.Loading)
    private var selected by mutableStateOf(listOf("vulnerability_activity"))

    private fun show() {
        rule.setScreen { CategoryChips(options, selected, onToggle = { toggled += it.value }, onRetry = {}) }
    }

    private fun savedChipWorks() {
        rule.waitForIdle()
        rule.onNodeWithText("vulnerability_activity").assertIsSelected().performClick()
        assertEquals(listOf("vulnerability_activity"), toggled)
        toggled.clear()
    }

    @Test
    fun `while the options load`() {
        show()
        savedChipWorks()
    }

    @Test
    fun `when the options fail, beside the retry`() {
        options.value = OptionsState.Failed(DataError.Network.NoConnection)
        show()
        savedChipWorks()
        rule.onNodeWithText("Try again").assertExists()
    }

    @Test
    fun `when the options leave the saved one out`() {
        options.value = OptionsState.Ready("", listOf(FilterOption("ransomware", "Ransomware")))
        show()
        savedChipWorks()
        rule.onNodeWithText("Ransomware").assertExists()
    }
}
