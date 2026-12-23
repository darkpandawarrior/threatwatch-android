package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.insight.FieldMatch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.MatchResult
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.assertSketchBudget
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class StoryDetailScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun hasClickLabel(label: String) =
        SemanticsMatcher("click label '$label'") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    private fun show(
        state: StoryDetailState,
        protected: Boolean = false,
        onRetry: () -> Unit = {},
        folded: Set<String> = emptySet(),
        onOpenSource: (String) -> Unit = {},
        why: WhyMatched? = null,
        onOpenFiltered: (FeedFilters) -> Unit = {},
        onOpenSubscription: (String) -> Unit = {},
        onWatch: ((Watch) -> Unit)? = {},
    ) = rule.setScreen { Screen(state, protected, onRetry, folded, onOpenSource, why, onOpenFiltered, onOpenSubscription, onWatch) }

    @Composable
    private fun Screen(
        state: StoryDetailState,
        protected: Boolean = false,
        onRetry: () -> Unit = {},
        folded: Set<String> = emptySet(),
        onOpenSource: (String) -> Unit = {},
        why: WhyMatched? = null,
        onOpenFiltered: (FeedFilters) -> Unit = {},
        onOpenSubscription: (String) -> Unit = {},
        onWatch: ((Watch) -> Unit)? = {},
    ) {
        var collapsed by remember { mutableStateOf(folded) }
        StoryDetailScreen(
            key = "k1",
            hintTitle = inventedStory().title,
            hintSection = inventedStory().sectionLabel,
            state = state,
            collapsed = collapsed,
            onCollapsedChange = { collapsed = it },
            onBack = {},
            onRetry = onRetry,
            onOpenSource = onOpenSource,
            screenProtected = protected,
            why = why,
            onOpenFiltered = onOpenFiltered,
            onOpenSubscription = onOpenSubscription,
            onWatch = onWatch,
            // Fixed, so the dates do not depend on the machine.
            zone = ZoneId.of("Asia/Kolkata"),
            clockNow = { now },
        )
    }

    private var now: Instant = inventedStory().publishedAt.plusSeconds(4_334)

    @Test
    fun aFreshStoryTicksItsAgeAndReadsItOnceWithoutSeconds() {
        show(StoryDetailState.Loaded(inventedStory()))
        rule.onNodeWithContentDescription("Published 1h ago").assertIsDisplayed()
    }

    @Test
    fun aStoryOlderThanAWeekHasTheDateOnly() {
        now = inventedStory().publishedAt.plusSeconds(9 * 86_400L)
        show(StoryDetailState.Loaded(inventedStory()))
        rule.onNodeWithTag("story-age").assertDoesNotExist()
    }

    @Test
    fun theMarkingStaysInTheTopBarWhileTheReportScrolls() {
        show(StoryDetailState.Loaded(longStory.copy(tlp = Tlp.Red)))
        scrollTo(hasText("Source") and isHeading())
        rule.onNodeWithContentDescription("Traffic light protocol: RED").assertIsDisplayed()
    }

    private val longStory =
        story().copy(
            summary = "Affiliates moved from Windows encryptors to hypervisors. ".repeat(30),
            howTheAttackWorks = "A phished VPN account, then lateral movement to vCenter. ".repeat(30),
        )

    private fun header(title: String) = rule.onNode(hasText(title) and isHeading())

    private fun chip(title: String) = rule.onNode(hasText(title) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun scrollTo(matcher: SemanticsMatcher) = rule.onNodeWithTag(STORY_LIST_TAG).performScrollToNode(matcher)

    private fun menu(item: String) {
        rule.onNodeWithContentDescription("Expand or collapse sections").performClick()
        rule.onNodeWithText(item).performClick()
        rule.waitForIdle()
    }

    /** The jump waits for a folded section to stop growing, which takes frames on the test clock. */
    private fun settle() {
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    @Test
    fun aLoadedStoryReadsTitleDateTakeawayThenTheNames() {
        val host = show(StoryDetailState.Loaded(inventedStory()))
        rule.waitForIdle()
        // In two parts: the space before PM differs between Java versions.
        rule.onNode(hasText("Dec 20, 2026, 3:30", substring = true) and hasText("PM · 3 min read · Example Source", substring = true)).assertIsDisplayed()
        rule.onNodeWithText(inventedStory().atAGlance).assertIsDisplayed()
        rule.onNodeWithText("Watch").assertIsDisplayed()
        chip("Summary").assertIsSelected()
        rule.onNodeWithText("Actor").assertIsDisplayed()
        rule.onNodeWithText("CVE-2026-0001").assertIsDisplayed()
        rule.onNodeWithText("T1486").assertIsDisplayed()
        rule.onAllNodes(hasText("Threat profile")).assertCountEquals(0)
        rule.assertSketchBudget()
        rule.captureVariants(host, "story_loaded")
    }

    /** Tall enough for the labelled rows under large text, which no phone-height picture reaches. */
    @Test
    @Config(qualifiers = "w393dp-h2000dp-mdpi")
    fun aWholeStory() {
        val host = show(StoryDetailState.Loaded(inventedStory()))
        rule.waitForIdle()
        rule.captureVariants(host, "story_whole")
    }

    @Test
    fun theProfileSaysWhichNameIsWhat() {
        show(StoryDetailState.Loaded(inventedStory()))
        rule.onNodeWithText("Indicator", substring = true, ignoreCase = true).assertDoesNotExist()
        listOf("Actor", "Malware", "Exploits", "Technique", "Sector", "Country").forEach {
            rule.onNodeWithText(it).assertExists()
        }
    }

    @Test
    fun aRestrictedStoryShowsTheScreenCaptureBlockedChipAndOneMovingScene() {
        val host = show(StoryDetailState.Loaded(inventedStory().copy(tlp = Tlp.Red)), protected = true)
        rule.waitForIdle()
        rule.onNodeWithText("Screen capture blocked").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:mini"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "story_restricted")
    }

    @Test
    fun anUnrestrictedStoryHasNoChipAndNoMini() {
        show(StoryDetailState.Loaded(story().copy(tlp = Tlp.Green)), protected = false)
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:mini"))
        assertEquals(0, rule.onAllNodesWithTextCount("Screen capture blocked"))
    }

    @Test
    fun theLoadingStateShowsTheHintTitleFromTheCard() {
        show(StoryDetailState.Loading)
        rule.waitForIdle()
        rule.onNodeWithText(inventedStory().title).assertIsDisplayed()
        rule.assertSketchBudget()
    }

    @Test
    fun aFailedLoadShowsTheWireFixerAndRetryCallsBack() {
        var retried = 0
        val host = show(StoryDetailState.Failed(DataError.Network.Timeout), onRetry = { retried++ })
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        // Capture before the tap: the old baseline caught the press ripple mid-animation.
        rule.captureVariants(host, "story_failed")
        rule.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun theLoadingAndFailedStatesHaveNoIndexBar() {
        show(StoryDetailState.Loading)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Expand or collapse sections").assertDoesNotExist()
    }

    @Test
    fun aSourceIsNamedInWordsAndNeverByItsServerId() {
        show(StoryDetailState.Loaded(story().copy(source = "gov_cert")))
        rule.waitForIdle()
        rule.onAllNodes(hasText("Government CERT", substring = true)).onFirst().assertExists()
        rule.onAllNodes(hasText("gov_cert", substring = true)).assertCountEquals(0)
    }

    @Test
    fun aSectionWithNothingInItIsInNeitherTheBodyNorTheIndex() {
        val bare =
            story().copy(
                actorNames = emptyList(),
                techniques = emptyList(),
                cves = emptyList(),
                howTheAttackWorks = "  ",
                analystObservation = null,
                source = "",
                sourceUrl = null,
            )
        show(StoryDetailState.Loaded(bare))
        rule.waitForIdle()
        chip("Summary").assertExists()
        listOf("At a glance", "Actor", "Exploits", "Technique", "How the attack works", "Analyst observation", "Tools and products", "Source").forEach {
            rule.onAllNodes(hasText(it)).assertCountEquals(0)
        }
    }

    @Test
    fun aHeadingFoldsItsSectionAndUnfoldsItAgain() {
        show(StoryDetailState.Loaded(story()))
        scrollTo(hasText("Summary") and isHeading())
        header("Summary").assert(hasStateDescription("Expanded")).performClick()
        rule.waitForIdle()
        header("Summary").assert(hasStateDescription("Collapsed"))
        // Only the heading and the index chip still say "Summary": the body, which says it too, has gone.
        rule.onAllNodes(hasText("Summary")).assertCountEquals(2)
        header("Summary").performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasText("Summary")).assertCountEquals(3)
    }

    @Test
    fun theMenuFoldsAndUnfoldsEverySection() {
        show(StoryDetailState.Loaded(inventedStory()))
        rule.waitForIdle()
        menu("Collapse all")
        // Folded, the headings stand with their summaries; the takeaway is not one of them and stays.
        rule.onNodeWithTag(STORY_LIST_TAG).performScrollToKey("lead")
        rule.onNodeWithText(inventedStory().atAGlance).assertIsDisplayed()
        listOf("Summary", "How the attack works", "Analyst observation", "Tools and products", "Source").forEach {
            scrollTo(hasText(it) and isHeading())
            header(it).assert(hasStateDescription("Collapsed"))
        }
        scrollTo(hasText("Tools and products") and isHeading())
        header("Tools and products").assert(hasText("Tools, Vendors, Products"))
        rule.onNodeWithText("Observation").assertDoesNotExist()
        rule.onNodeWithText("Open source").assertDoesNotExist()

        menu("Expand all")
        listOf("Summary", "How the attack works", "Analyst observation", "Tools and products", "Source").forEach {
            scrollTo(hasText(it) and isHeading())
            header(it).assert(hasStateDescription("Expanded"))
        }
    }

    @Test
    fun anIndexChipJumpsToItsSectionAndMarksIt() {
        show(StoryDetailState.Loaded(longStory))
        rule.waitForIdle()
        rule.onNodeWithText("Observation").assertDoesNotExist()
        chip("Analyst observation").performScrollTo().performClick()
        settle()
        rule.onNodeWithText("Observation").assertIsDisplayed()
        chip("Analyst observation").assertIsSelected()
    }

    @Test
    fun aJumpUnfoldsAFoldedSectionAndBringsItToTheTop() {
        show(StoryDetailState.Loaded(longStory), folded = StorySection.entries.map { it.name }.toSet())
        rule.waitForIdle()
        chip("Summary").performClick()
        settle()
        header("Summary").assert(hasStateDescription("Expanded"))
        // Just below the back button, which is 48dp tall.
        header("Summary").assertTopPositionInRootIsEqualTo(48.dp)
        chip("Summary").assertIsSelected()
    }

    @Test
    fun theSameJumpLandsWithMotionOn() {
        rule.setContent {
            TestTheme(reduced = false) { Screen(StoryDetailState.Loaded(longStory), folded = StorySection.entries.map { it.name }.toSet()) }
        }
        rule.waitForIdle()
        chip("Summary").performClick()
        settle()
        header("Summary").assertTopPositionInRootIsEqualTo(48.dp)
    }

    @Test
    fun theIndexFollowsTheScrollPosition() {
        show(StoryDetailState.Loaded(longStory))
        rule.waitForIdle()
        chip("Summary").assertIsSelected()
        rule.onNodeWithTag(STORY_LIST_TAG).performScrollToKey(StorySection.HowItWorks.name)
        rule.waitForIdle()
        chip("How the attack works").assertIsSelected()
        chip("Summary").assertIsNotSelected()
        rule.onNodeWithTag(STORY_LIST_TAG).performScrollToKey("header")
        rule.waitForIdle()
        chip("Summary").assertIsSelected()
    }

    @Test
    fun theSourceButtonStillHandsOverTheStoryLink() {
        var opened: String? = null
        show(StoryDetailState.Loaded(story()), onOpenSource = { opened = it })
        scrollTo(hasText("Open source"))
        rule.onNodeWithText("Open source").performClick()
        assertEquals("https://example.org/k1", opened)
    }

    @Test
    fun foldedSectionsKeepTheirHeadingsAndSummaries() {
        val host = show(StoryDetailState.Loaded(inventedStory()), folded = StorySection.entries.map { it.name }.toSet())
        // Past the lead, so that the picture is of the folded headings.
        rule.onNodeWithTag(STORY_LIST_TAG).performScrollToKey(StorySection.HowItWorks.name)
        rule.waitForIdle()
        rule.captureVariants(host, "story_folded")
    }

    private fun name(text: String) = rule.onNode(hasText(text) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

    @Test
    fun everyNameAppearsOnceAndOpensItsStories() {
        val opened = mutableListOf<FeedFilters>()
        show(StoryDetailState.Loaded(inventedStory()), onOpenFiltered = { opened += it })
        rule.waitForIdle()
        val story = inventedStory()
        val entity = { field: FilterField, value: String -> FeedFilters(entities = SubscriptionFilters().with(field, listOf(value))) }
        val expected =
            listOf(
                "Qilin" to entity(FilterField.Actors, "Qilin"),
                "Qilin.B" to entity(FilterField.RansomwareFamilies, "Qilin.B"),
                "CVE-2026-0001" to FeedFilters(cves = listOf("CVE-2026-0001")),
                "T1486" to entity(FilterField.Techniques, "T1486"),
                "T1078" to entity(FilterField.Techniques, "T1078"),
                "Rclone" to entity(FilterField.Tools, "Rclone"),
                "Northwind Systems" to entity(FilterField.Vendors, "Northwind Systems"),
                story.products.single() to entity(FilterField.Products, story.products.single()),
                "Transportation" to entity(FilterField.TargetSectors, "Transportation"),
                "India" to entity(FilterField.TargetCountries, "India"),
                "Germany" to entity(FilterField.TargetCountries, "Germany"),
            )
        expected.forEach { (text, filters) ->
            scrollTo(hasText(text))
            rule.onAllNodes(hasText(text)).assertCountEquals(1)
            name(text).assert(hasClickLabel("Show stories about $text")).performClick()
            assertEquals(filters, opened.last(), text)
        }
        assertEquals(expected.size, opened.size)
    }

    @Test
    fun aLongNameStaysInsideTheScreenAtTwiceTheTextSize() {
        val host = show(StoryDetailState.Loaded(inventedStory()))
        host.variant = Variant.DarkLarge
        rule.waitForIdle()
        val long = inventedStory().products.single()
        scrollTo(hasText(long))
        val chip = name(long).getUnclippedBoundsInRoot()
        assertTrue(chip.left >= 0.dp && chip.right <= rule.onRoot().getUnclippedBoundsInRoot().right, "chip at $chip")
    }

    @Test
    fun whatTheStoryLacksIsLeftOutOfTheDateLine() {
        show(StoryDetailState.Loaded(story().copy(publishedAt = Instant.EPOCH, readTimeMinutes = 0)))
        rule.waitForIdle()
        rule.onNode(hasText("Example Source") and !isHeading()).assertExists()
        rule.onAllNodes(hasText("1970", substring = true)).assertCountEquals(0)
        rule.onAllNodes(hasText("min read", substring = true)).assertCountEquals(0)
    }

    @Test
    fun theRansomwarePillOnlyShowsWhereTheSectionDoesNotAlreadySayIt() {
        var state by mutableStateOf<StoryDetailState>(StoryDetailState.Loaded(story().copy(sectionLabel = "Ransomware Activity")))
        rule.setScreen { Screen(state) }
        rule.waitForIdle()
        rule.onAllNodes(hasText("Ransomware")).assertCountEquals(0)
        state = StoryDetailState.Loaded(story().copy(sectionLabel = "Incidents and Breaches"))
        rule.waitForIdle()
        rule.onAllNodes(hasText("Ransomware")).assertCountEquals(1)
    }

    private fun checked(
        result: MatchResult,
        paused: Boolean = false,
    ) = WhyMatched.Checked("sub-7", "Watch", paused, result)

    @Test
    fun theWhyLineSaysWhatFitsAndWhatCouldNotBeChecked() {
        val on =
            listOf(
                FieldMatch(FilterField.Categories, listOf("Incidents and Breaches")),
                FieldMatch(FilterField.TargetSectors, listOf("Healthcare")),
            )
        var why by mutableStateOf<WhyMatched>(checked(MatchResult.Fits(on)))
        var opened: String? = null
        rule.setScreen { Screen(StoryDetailState.Loaded(story()), why = why, onOpenSubscription = { opened = it }) }

        fun says(text: String) {
            rule.waitForIdle()
            rule.onNodeWithText(text).assertIsDisplayed()
        }

        says("Fits \"Watch\": Category Incidents and Breaches, Sector Healthcare")
        rule.onNodeWithText("Open watch").performClick()
        assertEquals("sub-7", opened)
        rule.onAllNodes(hasText("This watch is paused.")).assertCountEquals(0)

        why = checked(MatchResult.Unknown(on.drop(1)))
        says("Fits \"Watch\" on Sector Healthcare. Category could not be checked.")
        why = checked(MatchResult.Unknown(emptyList()))
        says("Category could not be checked for \"Watch\".")
        why = checked(MatchResult.DoesNotFit, paused = true)
        says("This story does not fit the filters \"Watch\" has now.")
        says("This watch is paused.")
        why = WhyMatched.Unavailable
        says("This watch is no longer available.")
        rule.onAllNodes(hasText("Open watch")).assertCountEquals(0)
    }

    @Test
    fun aStoryFromTheFeedHasNoWhyLine() {
        show(StoryDetailState.Loaded(story()))
        rule.waitForIdle()
        rule.onAllNodes(hasText("Open watch")).assertCountEquals(0)
        rule.onAllNodes(hasText("Fits", substring = true)).assertCountEquals(0)
    }

    @Test
    fun aStoryOpenedFromAnAlertSaysWhyUnderTheDate() {
        val why = checked(MatchResult.Fits(listOf(FieldMatch(FilterField.Actors, listOf("Qilin")))))
        val host = show(StoryDetailState.Loaded(inventedStory()), why = why)
        rule.waitForIdle()
        rule.onNodeWithText("Fits \"Watch\": Actor Qilin").assertIsDisplayed()
        rule.captureVariants(host, "story_from_alert")
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
