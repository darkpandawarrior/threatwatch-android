package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AdaptiveListDetail
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskCommand
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskList
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.NavSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionsBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionsRail
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Now with the Ask bar and the sections under it, as the app puts them together. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class NowPicturesTest {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val now = Instant.parse("2026-12-22T12:00:00Z")

    private val sections =
        SectionsState.Loaded(
            listOf(Section("ransomware_activity", "Ransomware Activity"), Section("notable_vulnerabilities", "Notable Vulnerabilities")),
        )

    private val titles =
        listOf(
            "Qilin affiliates pivot to ESXi with a signed driver",
            "Edge VPN zero-day exploited against government networks",
            "Hospital network confirms outage after intrusion",
            "Phishing kit rotates domains every hour",
        )

    private val cards =
        List(6) { n ->
            StoryCard(
                activityKey = "k$n",
                title = titles[n % 4],
                atAGlance = "A signed driver switches off endpoint tools before the hypervisors are encrypted.",
                publishedAt = now.minus(Duration.ofHours(2L + n * 3)),
                sectionLabel = if (n % 2 == 0) "Ransomware Activity" else "Notable Vulnerabilities",
                readTimeMinutes = 3,
            )
        }

    private val brief =
        BriefUi.Ready(
            since = now.minus(Duration.ofHours(15)),
            lines =
                listOf(
                    BriefLine("6 new stories.", listOf("k0", "k1")),
                    BriefLine("Qilin is named in 2 of them.", listOf("k0")),
                ),
            removed = 0,
            source = AskSource.Rules,
            fresh = 6,
            stories = listOf(story("k0"), story("k1")).associateBy { it.activityKey },
        )

    private val places = listOf(NavSection("Now", Icons.Filled.Home), NavSection("Map", Icons.Filled.Place), NavSection("Watches", Icons.Filled.Notifications), NavSection("Lab", Icons.Filled.Build))

    @Composable
    private fun Now() =
        FeedScreen(
            items = pagingItemsOf(cards.groupedRows()),
            initialQuery = "",
            total = 80,
            offlineSince = null,
            sections = sections,
            selectedSection = null,
            onQueryChange = {},
            onSectionSelected = {},
            onRetrySections = {},
            onOpenStory = {},
            onOpenSettings = {},
            brief = brief,
            now = { now },
            live = LiveState(lastSuccessAt = now.minusSeconds(12)),
        )

    private fun List<StoryCard>.groupedRows(): List<FeedRow> {
        val day = now.atZone(ZoneOffset.UTC).toLocalDate()
        return listOf<FeedRow>(FeedRow.Day(day)) + map { FeedRow.Story(it, day) }
    }

    @Composable
    private fun Upright(content: @Composable () -> Unit) =
        Surface {
            Column {
                Box(Modifier.weight(1f)) { content() }
                AskBar(onOpen = {})
                SectionsBar(places, { it == 0 }, {})
            }
        }

    private fun picture(
        name: String,
        content: @Composable () -> Unit,
    ) {
        val host = rule.setScreen(content)
        rule.waitForIdle()
        rule.captureVariants(host, name)
    }

    @Test
    fun upright() = picture("now") { Upright { Now() } }

    @Test
    fun largeTextStillShowsAStoryOnTheFirstScreen() {
        val host = rule.setScreen { Upright { Now() } }
        host.variant = Variant.DarkLarge
        rule.waitForIdle()
        rule.onNodeWithText(cards.first().title).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-land-mdpi")
    fun sideways() =
        picture("now_sideways") {
            Surface {
                Row {
                    SectionsRail(places, { it == 0 }, {})
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.weight(1f)) { Now() }
                        AskBar(onOpen = {})
                    }
                }
            }
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tablet() =
        picture("now_tablet") {
            Upright {
                AdaptiveListDetail(
                    list = { Now() },
                    detail = { _, _ -> },
                    placeholder = { EmptyState(title = "Pick a story", body = "Choose a story from the list to read it here.", icon = Icons.Filled.Home) },
                )
            }
        }

    @Test
    fun askSheet() =
        picture("ask_sheet") {
            Surface {
                AskList(
                    {
                        listOf(
                            AskCommand("Filter stories", "Now") {},
                            AskCommand("What this screen shows", "Now") {},
                            AskCommand("Map", "Go to") {},
                            AskCommand("Watches", "Go to") {},
                            AskCommand("Pause India watch", "Watch") {},
                            AskCommand("Open India watch", "Watch") {},
                            AskCommand("Qilin", "Actor, 23 stories") {},
                        )
                    },
                    {},
                )
            }
        }
}
