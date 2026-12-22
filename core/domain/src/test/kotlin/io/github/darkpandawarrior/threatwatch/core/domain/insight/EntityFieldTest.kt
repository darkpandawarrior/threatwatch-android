package io.github.darkpandawarrior.threatwatch.core.domain.insight

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntityFieldTest {
    @Test
    fun `each field reads its own list`() {
        val story =
            story(
                actors = listOf("actor"),
                malware = listOf("malware"),
                cves = listOf("cve"),
                techniques = listOf("technique"),
                vendors = listOf("vendor"),
                products = listOf("product"),
                tools = listOf("tool"),
                sectors = listOf("sector"),
                countries = listOf("country"),
            )
        EntityField.entries.forEach { assertEquals(listOf(it.name.lowercase()), story.valuesOf(it)) }
    }

    @Test
    fun `a story names a value once, trimmed, and blanks are dropped`() {
        val story = story(actors = listOf(" LockBit ", "lockbit", "  ", "", "Akira"))
        assertEquals(listOf("LockBit", "Akira"), story.valuesOf(EntityField.Actor))
    }

    @Test
    fun `the same value does not depend on the phone's language`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("fin", valueKey(" FIN "))
            assertNull(valueKey("   "))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `only vulnerability ids have no subscription filter`() {
        assertEquals(listOf(EntityField.Cve), EntityField.entries.filter { it.filter == null })
    }
}
