package io.github.darkpandawarrior.threatwatch.core.domain.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandSearchTest {
    private val commands = listOf("Open Settings", "Pause India watch", "India", "Open British Indian Ocean Territory")

    private fun search(query: String) = searchCommands(commands, query) { it }

    @Test
    fun aBlankQueryKeepsEverything() {
        assertEquals(commands, search("  "))
    }

    @Test
    fun theStartBeatsAWordStartAndEveryWordMustMatch() {
        assertEquals(listOf("India", "Pause India watch", "Open British Indian Ocean Territory"), search("ind"))
        assertEquals(listOf("Pause India watch"), search("india pau"))
        assertEquals(emptyList<String>(), search("india qilin"))
    }

    @Test
    fun aWholeCveIdIsRecognised() {
        assertEquals("CVE-2026-12345", cveIn(" cve-2026-12345 "))
        assertNull(cveIn("CVE-2026"))
        assertNull(cveIn("about CVE-2026-12345"))
    }
}
