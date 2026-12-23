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

    /** The merged release manifest, libraries included: what a phone actually reads. */
    private val shipped get() = xml(requireNotNull(System.getProperty("threatwatch.mergedManifest")) { "run through Gradle" })

    @Test
    fun `the shipped app requests exactly the catalogued permissions`() {
        val requested = listOf("uses-permission", "uses-permission-sdk-23").flatMap { shipped.children(it) }.map { it.getAttributeNS(ns, "name") }
        val catalogued = PermissionCatalog.entries(shipped.getAttribute("package")).map { it.name }
        assertEquals(catalogued.sorted(), requested.sorted())
    }

    @Test
    fun `the shipped app exports only our four components and five guarded library ones`() {
        val nodes = shipped.children("application").single().childNodes
        val exported = (0 until nodes.length).map { nodes.item(it) }.filterIsInstance<Element>().filter { it.getAttributeNS(ns, "exported") == "true" }
        val unguarded = exported.filter { it.getAttributeNS(ns, "permission").isEmpty() }
        assertEquals(
            listOf("MainActivity", "ThreatsWidgetReceiver"),
            unguarded.map { it.getAttributeNS(ns, "name").substringAfterLast('.') }.sorted(),
        )
        assertEquals(
            listOf("DiagnosticsReceiver", "FirebaseInstanceIdReceiver", "GlanceRemoteViewsService", "ProfileInstallReceiver", "SubscriptionsTileService", "SystemJobService", "ThreatWatchAppFunctionService"),
            exported.minus(unguarded.toSet()).map { it.getAttributeNS(ns, "name").substringAfterLast('.') }.sorted(),
        )
        // Only the system may bind the tile.
        val tile = exported.single { it.getAttributeNS(ns, "name").endsWith(".SubscriptionsTileService") }
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tile.getAttributeNS(ns, "permission"))
        // And only the system may bind the assistant's functions, from the Android that defines that permission.
        val functions = exported.single { it.getAttributeNS(ns, "name").endsWith(".ThreatWatchAppFunctionService") }
        assertEquals("android.permission.BIND_APP_FUNCTION_SERVICE", functions.getAttributeNS(ns, "permission"))
        assertEquals("@bool/app_functions_supported", functions.getAttributeNS(ns, "enabled"))
    }

    @Test
    fun `advertising id collection is off`() {
        val flags = shipped.children("application").single().children("meta-data")
        val flag = flags.single { it.getAttributeNS(ns, "name") == "google_analytics_adid_collection_enabled" }
        assertEquals("false", flag.getAttributeNS(ns, "value"))
    }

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

    @Test
    fun `the source manifest exports the launcher, the widget and the function service and forces no cleartext or debuggable`() {
        val components = application.childNodes.let { n -> (0 until n.length).map { n.item(it) }.filterIsInstance<Element>() }
        val exported = components.filter { it.getAttributeNS(ns, "exported") == "true" }
        assertEquals(
            listOf(".MainActivity", ".widget.ThreatsWidgetReceiver", ".assistant.ThreatWatchAppFunctionService"),
            exported.map { it.getAttributeNS(ns, "name") },
        )
        // A widget host has to be able to reach the receiver; it may answer APPWIDGET_UPDATE and nothing else.
        val widget = exported.single { it.getAttributeNS(ns, "name") == ".widget.ThreatsWidgetReceiver" }
        val actions = widget.children("intent-filter").flatMap { it.children("action") }.map { it.getAttributeNS(ns, "name") }
        assertEquals(listOf("android.appwidget.action.APPWIDGET_UPDATE"), actions)
        // Every component with an intent-filter must say exported explicitly (required on API 31+).
        components.filter { it.children("intent-filter").isNotEmpty() }.forEach {
            assertTrue(it.hasAttributeNS(ns, "exported"), "${it.getAttributeNS(ns, "name")} needs an explicit android:exported")
        }
        assertFalse(application.hasAttributeNS(ns, "usesCleartextTraffic"), "cleartext is governed by network_security_config only")
        assertFalse(application.hasAttributeNS(ns, "debuggable"), "the build type decides debuggable, never the manifest")
        assertEquals("@xml/network_security_config", application.getAttributeNS(ns, "networkSecurityConfig"))
    }

    @Test
    fun `main network security config blocks cleartext, trusts system CAs and scopes user CAs to debug`() {
        val cfg = xml("src/main/res/xml/network_security_config.xml")
        val base = cfg.children("base-config").single()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        assertEquals(listOf("system"), base.children("trust-anchors").single().children("certificates").map { it.getAttribute("src") })
        assertTrue(cfg.children("domain-config").isEmpty(), "main has no per-domain exceptions")
        assertEquals(listOf("true"), base.children("certificateTransparency").map { it.getAttribute("enabled") })
        val debug = cfg.children("debug-overrides").single()
        assertTrue(debug.children("trust-anchors").single().children("certificates").any { it.getAttribute("src") == "user" })
    }

    @Test
    fun `the fake flavor config allows cleartext to loopback only`() {
        val cfg = xml("src/fake/res/xml/network_security_config.xml")
        assertEquals("false", cfg.children("base-config").single().getAttribute("cleartextTrafficPermitted"))
        val transparency = cfg.children("base-config").single().children("certificateTransparency")
        assertEquals(listOf("true"), transparency.map { it.getAttribute("enabled") }, "HTTPS keeps Certificate Transparency")
        val domains = cfg.children("domain-config").flatMap { it.children("domain") }.map { it.textContent.trim() }.toSet()
        assertEquals(setOf("127.0.0.1", "localhost"), domains)
        assertTrue(cfg.children("debug-overrides").isEmpty())
    }

    @Test
    fun `source rules - immutable pending intents, no WebView, no javascript bridge`() {
        val roots = listOf("src", "../core", "../feature").map(::File)
        val sources = roots.flatMap { r -> r.walkTopDown().filter { it.extension == "kt" && "/src/main/" in it.path.replace('\\', '/') + "/" || (it.extension == "kt" && it.path.startsWith("src/main")) }.toList() }
        assertTrue(sources.isNotEmpty())
        for (f in sources) {
            // Comments may name the things we forbid (ExternalLinks explains why there is no WebView).
            val text = f.readLines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/*") }.joinToString("\n")
            Regex("""PendingIntent\.get\w+\(""").findAll(text).forEach { m ->
                val call = text.substring(m.range.first, minOf(text.length, m.range.first + 400))
                assertTrue("FLAG_IMMUTABLE" in call, "PendingIntent without FLAG_IMMUTABLE in ${f.path}")
            }
            assertFalse(Regex("""\bWebView\b|addJavascriptInterface|setJavaScriptEnabled""").containsMatchIn(text), "WebView use in ${f.path}")
        }
    }

    @Test
    fun `release build is minified with full mode, strips verbose logs and keeps rules minimal`() {
        val gradle = File("build.gradle.kts").readText()
        val release = gradle.substringAfter("release {").substringBefore("}")
        assertTrue("isMinifyEnabled = true" in release && "isShrinkResources = true" in release)
        assertFalse("isDebuggable" in gradle, "debuggable comes from the build type default, never forced")
        // R8 full mode is the AGP default; the only way to lose it is this opt-out property.
        assertFalse(Regex("""android\.enableR8\.fullMode\s*=\s*false""").containsMatchIn(File("../gradle.properties").readText()))
        val rules = File("proguard-rules.pro").readText().lines().filterNot { it.trim().startsWith("#") }.joinToString("\n")
        assertTrue(Regex("""-assumenosideeffects class android\.util\.Log""").containsMatchIn(rules))
        listOf("v", "d", "i").forEach { assertTrue("int $it(...)" in rules, "Log.$it must be stripped") }
        assertFalse("-dontobfuscate" in rules || "-dontoptimize" in rules || "-dontshrink" in rules)
        assertFalse(Regex("""-keep\s+class\s+\*\*""").containsMatchIn(rules), "no blanket keep rules")
    }

    @Test
    fun `shortcuts, per-app language and predictive back are declared`() {
        assertEquals("@xml/locales_config", application.getAttributeNS(ns, "localeConfig"))
        assertEquals("true", application.getAttributeNS(ns, "enableOnBackInvokedCallback"))
        val locales = xml("src/main/res/xml/locales_config.xml").children("locale").map { it.getAttributeNS(ns, "name") }
        assertEquals(listOf("en"), locales)
        val main = application.children("activity").single { it.getAttributeNS(ns, "name") == ".MainActivity" }
        assertEquals("@xml/shortcuts", main.children("meta-data").single { it.getAttributeNS(ns, "name") == "android.app.shortcuts" }.getAttributeNS(ns, "resource"))
        val shortcuts = xml("src/main/res/xml/shortcuts.xml").children("shortcut")
        assertEquals(listOf("search", "new_subscription", "alerts"), shortcuts.map { it.getAttributeNS(ns, "shortcutId") })
        // Every shortcut is an explicit intent at our own activity with a link the app whitelists.
        shortcuts.forEach {
            val intent = it.children("intent").single()
            assertEquals("io.github.darkpandawarrior.threatwatch", intent.getAttributeNS(ns, "targetPackage"))
            assertTrue(intent.getAttributeNS(ns, "data").startsWith("threatwatch://open/"))
        }
    }
}
