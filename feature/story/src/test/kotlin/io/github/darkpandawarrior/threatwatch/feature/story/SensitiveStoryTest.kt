package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SensitiveStoryTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun restrictedAndUnknownTextIsMarkedAndShareableTextIsNot() {
        var tlp by mutableStateOf<Tlp?>(null)
        rule.setContent { Text("Report", Modifier.sensitiveStoryText(tlp)) }
        val marked =
            (Tlp.entries + null).associateWith {
                tlp = it
                rule.waitForIdle()
                rule
                    .onNodeWithText("Report")
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsProperties.IsSensitiveData) == true
            }
        assertEquals(
            mapOf(
                Tlp.Clear to false,
                Tlp.Green to false,
                Tlp.Amber to true,
                Tlp.AmberStrict to true,
                Tlp.Red to true,
                Tlp.Unknown to true,
                null to true,
            ),
            marked,
        )
    }

    /** What Android hands an accessibility service that does not declare itself an accessibility tool. */
    private fun nodeForOtherServices(text: String): Any? {
        val node = rule.onNodeWithText(text).fetchSemanticsNode()
        val view = (node.root as ViewRootForTest).view
        return rule.runOnIdle { view.accessibilityNodeProvider.createAccessibilityNodeInfo(node.id) }
    }

    private fun showBoth() =
        rule.setContent {
            Column {
                Text("Restricted", Modifier.sensitiveStoryText(Tlp.Amber))
                Text("Public", Modifier.sensitiveStoryText(Tlp.Clear))
            }
        }

    @Test
    @Config(sdk = [34])
    fun fromAndroid14OtherServicesGetNoRestrictedText() {
        showBoth()
        assertNull(nodeForOtherServices("Restricted"))
        assertNotNull(nodeForOtherServices("Public"))
    }

    @Test
    @Config(sdk = [26, 33])
    fun olderVersionsReadItAsBefore() {
        showBoth()
        assertNotNull(nodeForOtherServices("Restricted"))
        assertNotNull(nodeForOtherServices("Public"))
    }
}
