package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.PushWindow
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class AlertsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val at = Instant.parse("2026-12-22T09:00:00Z")

    private fun card(
        key: String,
        title: String,
        section: String,
    ) = StoryCard(key, title, "What happened, in a sentence.", at.plusSeconds(600), section, 3)

    private val stories =
        listOf(
            card("k1", "Qilin hits a hospital network", "Ransomware Activity"),
            card("k2", "Edge device flaw under attack", "Notable Vulnerabilities"),
            card("k3", "Akira lists a logistics firm", "Ransomware Activity"),
        )

    private var category by mutableStateOf<String?>(null)
    private var collapsed by mutableStateOf(emptyList<String>())

    @Composable
    private fun Screen(shown: List<StoryCard> = stories) =
        AlertsScreen(
            state = AlertsState.Loaded(WindowMatches(PushWindow("w1", at, at.plusSeconds(3_600), shown.size, at), shown)),
            windowId = "w1",
            onBack = {},
            onRetry = {},
            onOpenStory = {},
            zone = ZoneOffset.UTC,
            now = at.plusSeconds(3_600),
            category = category,
            collapsed = collapsed,
            onCategory = { category = it },
            onExpandedChange = { section, open -> collapsed = if (open) collapsed - section else collapsed + section },
        )

    private fun scrollTo(text: String) = rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text))

    @Test
    fun byDefaultEveryStoryIsThereUnderItsCategory() {
        val host = rule.setScreen { Screen() }
        rule.waitForIdle()
        rule.onNodeWithText("All 3").assertIsSelected()
        rule.onNodeWithText("Ransomware Activity 2").assertExists()
        rule.onNodeWithText("Notable Vulnerabilities 1").assertExists()
        rule.captureVariants(host, "alerts_grouped")
        stories.forEach {
            scrollTo(it.title)
            rule.onNodeWithText(it.title).assertExists()
        }
    }

    @Test
    fun aCategoryChipNarrowsToItsStories() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        rule.onNodeWithText("Notable Vulnerabilities 1").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Notable Vulnerabilities 1").assertIsSelected()
        scrollTo("Edge device flaw under attack")
        rule.onNodeWithText("Qilin hits a hospital network").assertDoesNotExist()
        rule.onNodeWithText("Akira lists a logistics firm").assertDoesNotExist()
    }

    @Test
    fun aSectionHeaderCollapsesItsStoriesAndSaysSo() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        scrollTo("Ransomware Activity")
        val header = rule.onNode(hasText("Ransomware Activity") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        header.performClick()
        rule.waitForIdle()
        header.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        rule.onNodeWithText("Qilin hits a hospital network").assertDoesNotExist()
        scrollTo("Edge device flaw under attack")
        rule.onNodeWithText("Edge device flaw under attack").assertExists()
    }

    @Test
    fun oneCategoryNeedsNoChips() {
        rule.setScreen { Screen(stories.filter { it.sectionLabel == "Ransomware Activity" }) }
        rule.waitForIdle()
        rule.onNodeWithText("All 2").assertDoesNotExist()
    }
}
