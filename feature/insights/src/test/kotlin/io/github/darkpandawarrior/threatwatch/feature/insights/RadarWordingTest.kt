package io.github.darkpandawarrior.threatwatch.feature.insights

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The radar counts stories. Its words must not turn a count into a judgement the data cannot support. */
class RadarWordingTest {
    @Test
    fun `the map says it follows India's official borders and claims no neutrality`() {
        val words = File("src/main/res/values/strings.xml").readText()
        assertEquals(false, "no side on any border" in words)
        assertEquals(true, "except India\\'s, which follow its official map" in words)
    }

    @Test
    fun `no string claims a direction, a history or a danger`() {
        val words = File("src/main/res/values/strings.xml").readText()
        val banned = Regex("trend|surg|first seen|risk|severity|critical|spik|percent|%%", RegexOption.IGNORE_CASE)
        assertEquals(emptyList<String>(), banned.findAll(words).map { it.value }.toList())
    }
}
