package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage

/** The placement rule as a test: at most one full Sentinels scene and one mini on screen. */
fun ComposeContentTestRule.assertSketchBudget() {
    val full = onAllNodesWithTagUnmerged("sketch:full")
    val mini = onAllNodesWithTagUnmerged("sketch:mini")
    check(full <= 1) { "$full full sketch scenes on screen, the rule is one" }
    check(mini <= 1) { "$mini mini sketch scenes on screen, the rule is one" }
}

/** How many sketch scenes with this tag are composed and placed. */
fun ComposeContentTestRule.sketchCount(tag: String): Int = onAllNodesWithTagUnmerged(tag)

private fun ComposeContentTestRule.onAllNodesWithTagUnmerged(tag: String): Int =
    onAllNodes(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size

/**
 * Writes (record) or compares (verify) the whole window as `src/test/screenshots/<name>.png` in the module under
 * test. A small change threshold absorbs anti-aliasing noise without hiding a colour or layout change.
 */
fun ComposeContentTestRule.captureScreen(name: String) {
    onRoot().captureRoboImage(
        filePath = "src/test/screenshots/$name.png",
        roborazziOptions = ScreenshotOptions,
    )
}

private val ScreenshotOptions =
    RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f))


/** The three looks every screen is baselined in. Reduced motion is on for all of them, so the pictures are stable. */
enum class Variant(
    val suffix: String,
    val mode: ThemeMode,
    val fontScale: Float,
) {
    Light("light", ThemeMode.Light, 1f),
    Dark("dark", ThemeMode.Dark, 1f),
    DarkLarge("dark_2x", ThemeMode.Dark, 2f),
}

/** The look a screen is currently shown in; flip [variant] and wait for idle to restyle without recomposing the screen's state. */
class ScreenHost {
    var variant by mutableStateOf(Variant.Dark)
}

/**
 * Shows [content] in the app theme, dark by default, and returns the handle that switches the look. Ripples are off:
 * the platform draws them on its own clock, which the test clock cannot advance, so a tap could leave one in a screenshot.
 */
@OptIn(ExperimentalMaterial3Api::class)
fun ComposeContentTestRule.setScreen(content: @Composable () -> Unit): ScreenHost {
    val host = ScreenHost()
    setContent { TestTheme(host.variant.mode, host.variant.fontScale) { CompositionLocalProvider(LocalRippleConfiguration provides null) { content() } } }
    return host
}

/** Records or verifies `<name>_light`, `<name>_dark` and `<name>_dark_2x`, leaving the host on dark. */
fun ComposeContentTestRule.captureVariants(
    host: ScreenHost,
    name: String,
) {
    Variant.entries.forEach {
        host.variant = it
        waitForIdle()
        captureScreen("${name}_${it.suffix}")
    }
    host.variant = Variant.Dark
    waitForIdle()
}
