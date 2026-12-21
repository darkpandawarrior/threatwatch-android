package io.github.darkpandawarrior.threatwatch.core.designsystem

import io.github.darkpandawarrior.threatwatch.core.designsystem.component.sectionAccentIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SectionAccentTest {
    @Test
    fun theSameSectionAlwaysGetsTheSameSlot() {
        assertEquals(sectionAccentIndex("Ransomware Activity", 6), sectionAccentIndex("  ransomware activity ", 6))
    }

    @Test
    fun everySlotIsInRange() {
        listOf("", "a", "Notable Vulnerabilities", "Incidents and Breaches", "Geopolitical / Nation-State Watch").forEach {
            assertTrue(sectionAccentIndex(it, 6) in 0..5)
        }
    }
}
