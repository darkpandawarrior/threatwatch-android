package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.insight.FieldMatch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.MatchResult
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a service that is not an accessibility tool can read off the whole screen, from Android 14. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h3000dp-mdpi")
class StoryDetailSensitiveTextTest {
    @get:Rule val rule = createComposeRule()

    private val story =
        inventedStory().copy(
            howTheAttackWorks = "The account had no second factor.",
            analystObservation = "Console access is the step to watch.",
        )
    private val why =
        WhyMatched.Checked("s1", "Freight watch", paused = false, result = MatchResult.Fits(listOf(FieldMatch(FilterField.Actors, listOf("Qilin")))))

    /** Words of the report, or taken from it, in every place the screen shows them. */
    private val reportText =
        listOf("Qilin", "hypervisor", "virtualisation", "second factor", "Console access", "T1486", "Rclone", "Northwind", "Freight watch")

    private var folded by mutableStateOf(emptySet<String>())

    private fun show(tlp: Tlp) =
        rule.setContent {
            TestTheme {
                StoryDetailScreen(
                    key = "k1",
                    hintTitle = null,
                    hintSection = null,
                    state = StoryDetailState.Loaded(story.copy(tlp = tlp)),
                    collapsed = folded,
                    onCollapsedChange = { folded = it },
                    onBack = {},
                    onRetry = {},
                    onOpenSource = {},
                    why = why,
                )
            }
        }

    private fun readByOtherServices(): String {
        rule.waitForIdle()
        val nodes = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        val view = (nodes.first().root as ViewRootForTest).view
        return rule.runOnIdle {
            nodes
                .mapNotNull { view.accessibilityNodeProvider.createAccessibilityNodeInfo(it.id) }
                .joinToString("\n") { "${it.text.orEmpty()} ${it.contentDescription.orEmpty()}" }
        }
    }

    private fun CharSequence?.orEmpty(): CharSequence = this ?: ""

    private fun readable(): List<String> = readByOtherServices().let { all -> reportText.filter { it in all } }

    @Test
    fun `no text of a restricted report reaches them, open or folded`() {
        show(Tlp.Amber)
        assertEquals(emptyList(), readable(), "open")

        folded = StorySection.entries.map { it.name }.toSet()
        assertEquals(emptyList(), readable(), "folded")
    }

    /** The check above only means something if the same walk finds the text of a report that may be shared. */
    @Test
    fun `a report that may be shared reads as before`() {
        show(Tlp.Clear)
        assertEquals(reportText, readable())

        folded = StorySection.entries.map { it.name }.toSet()
        assertTrue("Qilin" in readByOtherServices(), "the folded summaries")
    }
}
