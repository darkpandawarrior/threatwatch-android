package io.github.darkpandawarrior.threatwatch.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusTone
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.asLabelOn
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.DarkSemanticColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.LightSemanticColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatDarkColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatLightColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.TlpColors
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun contrast(
    a: Color,
    b: Color,
): Double {
    val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (hi + 0.05) / (lo + 0.05)
}

class PaletteContrastTest {
    @Test
    fun `body text clears AAA on both canvases`() {
        assertTrue(contrast(ThreatDarkColors.onSurface, ThreatDarkColors.surface) >= 7.0)
        assertTrue(contrast(ThreatLightColors.onSurface, ThreatLightColors.surface) >= 7.0)
    }

    @Test
    fun `secondary text and primary accent clear AA in both themes`() {
        listOf(ThreatDarkColors, ThreatLightColors).forEach { scheme ->
            assertTrue(contrast(scheme.onSurfaceVariant, scheme.surface) >= 4.5)
            assertTrue(contrast(scheme.primary, scheme.background) >= 4.5)
            assertTrue(contrast(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5)
            assertTrue(contrast(scheme.onPrimary, scheme.primary) >= 4.5)
        }
    }

    @Test
    fun `selected is the primary fill and never the warning colour`() {
        listOf(ThreatDarkColors to DarkSemanticColors, ThreatLightColors to LightSemanticColors).forEach { (scheme, semantic) ->
            // Material fills the selected tab, chip and segment with the secondary container.
            assertEquals(scheme.primaryContainer, scheme.secondaryContainer)
            assertEquals(scheme.onPrimaryContainer, scheme.onSecondaryContainer)
            assertTrue(contrast(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5)
            // Offline and not-current banners keep amber.
            assertEquals(scheme.secondary, semantic.warning)
        }
    }

    @Test
    fun `warning danger and ransomware read on their own theme surface`() {
        listOf(
            Triple(DarkSemanticColors, ThreatDarkColors.surface, "dark"),
            Triple(LightSemanticColors, ThreatLightColors.surface, "light"),
        ).forEach { (sem, surface, name) ->
            listOf(sem.warning, sem.danger, sem.ransomware, sem.success, sem.info).forEach {
                assertTrue("$name $it", contrast(it, surface) >= 4.5)
            }
        }
    }

    @Test
    fun `every TLP colour is legible on the protocol black badge`() {
        Tlp.entries.forEach { assertTrue("$it", contrast(TlpColors.of(it), TlpColors.TlpBlack) >= 4.5) }
    }

    @Test
    fun `TLP labels are distinct and amber strict is its own label`() {
        val labels = Tlp.entries.map(TlpColors::label)
        assertEquals(labels.size, labels.toSet().size)
        assertEquals("TLP:AMBER+STRICT", TlpColors.label(Tlp.AmberStrict))
    }

    @Test
    fun `status tone labels clear 4_5 on their own tint`() {
        listOf(ThreatDarkColors, ThreatLightColors).forEach { scheme ->
            StatusTone.entries.forEach { tone ->
                val tint = androidx.compose.ui.graphics.lerp(scheme.surface, tone.color, 0.14f)
                assertTrue("$tone", contrast(tone.color.asLabelOn(scheme.onSurface), tint) >= 4.5)
            }
        }
    }

    private fun ColorScheme.containers() =
        listOf(surfaceContainerLowest, surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest, surfaceVariant)

    @Test
    fun `secondary text clears AA on every surface container step`() {
        listOf(ThreatDarkColors, ThreatLightColors).forEach { scheme ->
            scheme.containers().forEach { fill ->
                assertTrue("onSurfaceVariant on $fill", contrast(scheme.onSurfaceVariant, fill) >= 4.5)
                assertTrue("onSurface on $fill", contrast(scheme.onSurface, fill) >= 7.0)
            }
        }
    }

    @Test
    fun `the section chip and the card's age and read time clear AA on their own fills`() {
        listOf(ThreatDarkColors, ThreatLightColors).forEach { scheme ->
            assertTrue("chip", contrast(scheme.onSurfaceVariant, scheme.surfaceContainerHighest) >= 4.5)
            assertTrue("card meta", contrast(scheme.onSurfaceVariant, scheme.surfaceContainerLow) >= 4.5)
        }
    }

    @Test
    fun `dark card borders and outlines are visible against the surface (non-text 3 to 1)`() {
        assertTrue(contrast(ThreatDarkColors.outlineVariant, ThreatDarkColors.surface) >= 3.0)
        assertTrue(contrast(ThreatDarkColors.outlineVariant, ThreatDarkColors.surfaceContainerLow) >= 3.0)
        listOf(ThreatDarkColors, ThreatLightColors).forEach { scheme ->
            assertTrue(contrast(scheme.outline, scheme.surface) >= 3.0)
        }
    }

    @Test
    fun `the TLP badge edge is visible against both surfaces, not just its black fill`() {
        // Dark canvas: the black pill vanishes, so the 1dp ring (the TLP colour itself, as TlpBadge draws it) is the edge.
        Tlp.entries.forEach { tlp ->
            assertTrue("$tlp ring", contrast(TlpColors.of(tlp), ThreatDarkColors.surface) >= 3.0)
        }
        // Light canvas: the black pill itself is the edge, far above 3:1.
        assertTrue(contrast(TlpColors.TlpBlack, ThreatLightColors.surface) >= 3.0)
    }

    @Test
    fun `sketch ink at 85 percent clears 4_5 on the fills a scene is drawn on`() {
        listOf(ThreatDarkColors, ThreatLightColors).forEach { scheme ->
            listOf(scheme.surface, scheme.background, scheme.surfaceContainerLow, scheme.surfaceContainer, scheme.surfaceContainerHigh).forEach { fill ->
                val ink = scheme.onSurface.copy(alpha = 0.85f).compositeOver(fill)
                assertTrue("ink on $fill", contrast(ink, fill) >= 4.5)
            }
        }
    }
}
