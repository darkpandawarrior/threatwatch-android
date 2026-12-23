package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.sectionColor
import io.github.darkpandawarrior.threatwatch.core.uitest.captureScreen
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun at(time: String) = Instant.parse("2026-10-23T$time:00Z")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w240dp-h120dp-xxhdpi")
class AlertDialTest {
    @get:Rule val compose = createComposeRule()

    private val stories =
        listOf(
            at("03:10") to "Ransomware activity",
            at("09:00") to "Notable vulnerabilities",
            at("15:30") to "Incidents and breaches",
            at("15:31") to "Ransomware activity",
            at("15:45") to "A section the app does not know",
        )

    @Test
    fun `stories at one time step inwards and the fourth moves along`() {
        val spots = dialSpots(List(5) { at("06:00") }, ZoneOffset.UTC)
        assertEquals(listOf(0, 1, 2, 0, 1), spots.map { it.step })
        assertEquals(listOf(0f, 0f, 0f, 14f, 14f), spots.map { it.degrees })
    }

    @Test
    fun `a story at six in the morning is drawn at three o'clock in its section's colour`() {
        val pixels = alertDial(listOf(at("06:00") to "Ransomware activity"), ZoneOffset.UTC, true, 144).toPixelMap()
        // The rim is 20 of the picture's 48 units from the middle, and one unit is three pixels here.
        assertEquals(sectionColor("Ransomware activity", true), pixels[72 + 60, 72])
    }

    @Test
    fun `the dial in the dark theme`() = picture(ThemeMode.Dark, "alert_dial_dark")

    @Test
    fun `the dial in the light theme`() = picture(ThemeMode.Light, "alert_dial_light")

    /** At the size the shade shows it, and larger so the marks can be checked. */
    private fun picture(
        theme: ThemeMode,
        name: String,
    ) {
        val image = alertDial(stories, ZoneOffset.UTC, theme == ThemeMode.Dark, 144)
        compose.setContent {
            TestTheme(theme) {
                Surface {
                    Row(Modifier.padding(12.dp)) {
                        Image(image, contentDescription = null, Modifier.size(48.dp))
                        Image(image, contentDescription = null, Modifier.padding(start = 24.dp).size(96.dp))
                    }
                }
            }
        }
        compose.captureScreen(name)
    }
}
