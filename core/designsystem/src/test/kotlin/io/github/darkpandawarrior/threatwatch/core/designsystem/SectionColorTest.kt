package io.github.darkpandawarrior.threatwatch.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatDarkColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatLightColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.sectionColor
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SectionColorTest {
    private val sections =
        listOf(
            "General Threat Activity",
            "Geopolitical / Nation-State Watch",
            "Incidents and Breaches",
            "Law Enforcement & Takedowns",
            "Notable Vulnerabilities",
            "Ransomware Activity",
            "Third-Party / Supply Chain Risk",
        )

    private fun contrast(
        a: Color,
        b: Color,
    ): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun `every section has its own colour that reads on the surfaces it sits on`() {
        listOf(true to ThreatDarkColors, false to ThreatLightColors).forEach { (dark, scheme) ->
            val colors = sections.map { assertNotNull(sectionColor(it, dark), it) }
            assertEquals(sections.size, colors.toSet().size)
            colors.forEachIndexed { i, color ->
                listOf(scheme.surface, scheme.background, scheme.surfaceContainer).forEach {
                    assertTrue(contrast(color, it) >= 4.5f, "${sections[i]} dark=$dark ${contrast(color, it)}")
                }
            }
        }
    }

    @Test
    fun `a section the app does not know has no colour of its own`() {
        assertNull(sectionColor("Something New", dark = true))
    }
}
