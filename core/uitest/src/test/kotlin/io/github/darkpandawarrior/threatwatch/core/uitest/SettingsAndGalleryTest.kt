package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChipRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusTone
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.LeadStory
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TlpBadge
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.AllClearWave
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.AlarmBell
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.BugHunt
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ChaosMonkey
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.DetectiveSearch
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardAsleep
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardWakes
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.OfflineUmbrella
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShieldDeflect
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShieldDrawOn
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShushCamera
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SweepToBin
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.WireFixer
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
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
class SettingsAndGalleryTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theComponentGalleryShowsCardsChipsBadgesAndStates() {
        val host =
            rule.setScreen {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LeadStory("k1", "Qilin affiliates pivot to ESXi with a signed driver", "Hits healthcare organisations in India.", "Ransomware Activity", "2h ago", 3, {})
                    StoryRow("k2", "Edge VPN zero-day exploited against government networks", "Notable Vulnerabilities", "5h ago", {})
                    SectionChipRow(listOf(ChipOption(null, "All"), ChipOption("a", "Ransomware"), ChipOption("b", "Vulnerabilities")), "a", {})
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tlp.entries.filter { it != Tlp.Unknown }.forEach { TlpBadge(it) }
                        StatusPill("Active", StatusTone.Success)
                        StatusPill("Paused", StatusTone.Neutral)
                    }
                    EmptyState("No stories yet", body = "New threat reports will show up here.", modifier = Modifier.widthIn(max = 360.dp))
                }
            }
        rule.waitForIdle()
        rule.captureVariants(host, "gallery_components")
    }

    @Test
    fun errorStateWithRoomShowsTheWireFixerAndInAShortBoxItDoesNot() {
        rule.setScreen { ErrorState("The server took too long to answer.", onRetry = {}) }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
    }

    @Test
    fun errorStateInAShortBoxDropsTheSketch() {
        rule.setScreen { ErrorState("Short box.", Modifier.padding(0.dp).widthIn(max = 300.dp), onRetry = {}, illustration = null) }
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:full"))
    }
}

/** Every scene on one tall page, in the key pose reduced motion shows. Tall window so nothing is below the fold. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h1300dp-mdpi")
class SceneGalleryTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun everySceneDrawsItsKeyPoseAndTheMinisAreMini() {
        val host =
            rule.setScreen {
                Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Full scenes at their key pose")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // Two to a row.
                        val w = Modifier.width(186.dp)
                        DetectiveSearch(w); GuardAsleep(w); GuardWakes(w); ShieldDeflect(w); OfflineUmbrella(w)
                        WireFixer(w); AlarmBell(w); AllClearWave(w); SweepToBin(w); ChaosMonkey(w); ShushCamera(w); BugHunt(w); ShieldDrawOn(w)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GuardAsleep(compact = true); GuardWakes(compact = true); ShieldDeflect(compact = true)
                        OfflineUmbrella(compact = true); SweepToBin(compact = true); ShushCamera(compact = true)
                    }
                }
            }
        rule.waitForIdle()
        assertEquals(13, rule.sketchCount("sketch:full"))
        assertEquals(6, rule.sketchCount("sketch:mini"))
        // The count includes a scene pushed off the picture, so look at where each one is.
        for (tag in listOf("sketch:full", "sketch:mini")) {
            val scenes = rule.onAllNodesWithTag(tag, useUnmergedTree = true)
            repeat(rule.sketchCount(tag)) { scenes[it].assertIsDisplayed() }
        }
        rule.captureVariants(host, "gallery_scenes")
    }
}
