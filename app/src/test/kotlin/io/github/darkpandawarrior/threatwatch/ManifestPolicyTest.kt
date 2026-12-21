package io.github.darkpandawarrior.threatwatch

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Guards the security-relevant source files, which a refactor can weaken without breaking a build.
 * Gradle runs unit tests with the module directory as the working directory, so paths are module-relative.
 */
class ManifestPolicyTest {
    private val ns = "http://schemas.android.com/apk/res/android"

    private fun xml(path: String): Element {
        val f = File(path)
        assertTrue(f.exists(), "missing $path (working dir ${File(".").absoluteFile})")
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        return factory.newDocumentBuilder().parse(f).documentElement
    }

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == tag }.map { it as Element }

    private val manifest get() = xml("src/main/AndroidManifest.xml")
    private val application get() = manifest.children("application").single()

    @Test
    fun `backup is off and both extraction rule sets exclude every domain`() {
        assertEquals("false", application.getAttributeNS(ns, "allowBackup"))
        assertEquals("@xml/data_extraction_rules", application.getAttributeNS(ns, "dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttributeNS(ns, "fullBackupContent"))
        val domains = setOf("root", "file", "database", "sharedpref", "external")
        val rules = xml("src/main/res/xml/data_extraction_rules.xml")
        for (section in listOf("cloud-backup", "device-transfer")) {
            val s = rules.children(section).single()
            assertEquals(domains, s.children("exclude").map { it.getAttribute("domain") }.toSet(), section)
            assertTrue(s.children("include").isEmpty(), "$section must not include anything")
        }
        val legacy = xml("src/main/res/xml/backup_rules.xml")
        assertEquals(domains, legacy.children("exclude").map { it.getAttribute("domain") }.toSet())
        assertTrue(legacy.children("include").isEmpty())
    }
}
