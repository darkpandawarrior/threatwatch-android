package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The push wiring is split across the manifest, a string and a constant; this keeps the three in step. */
class PushPolicyTest {
    private val ns = "http://schemas.android.com/apk/res/android"

    private val application: Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File("src/main/AndroidManifest.xml")).documentElement
            .getElementsByTagName("application").item(0) as Element

    private fun Element.all(tag: String) = getElementsByTagName(tag).let { n -> (0 until n.length).map { n.item(it) as Element } }

    @Test
    fun `the messaging service is private and listens for FCM only`() {
        val service = application.all("service").single { it.getAttributeNS(ns, "name") == ".push.ThreatWatchMessagingService" }
        assertEquals("false", service.getAttributeNS(ns, "exported"))
        val actions = service.all("action").map { it.getAttributeNS(ns, "name") }
        assertEquals(listOf("com.google.firebase.MESSAGING_EVENT"), actions)
    }

    @Test
    fun `the FCM default channel is the alerts channel the app creates`() {
        val meta = application.all("meta-data").single { it.getAttributeNS(ns, "name") == "com.google.firebase.messaging.default_notification_channel_id" }
        assertEquals("@string/channel_alerts_id", meta.getAttributeNS(ns, "value"))
        val strings = File("src/main/res/values/strings.xml").readText()
        val id = Regex("""name="channel_alerts_id"[^>]*>([^<]+)<""").find(strings)?.groupValues?.get(1)
        assertNotNull(id)
        assertEquals(ThreatWatchChannels.ALERTS, id)
    }

    @Test
    fun `notification messages are handed to the app, which alone knows whether the user is signed in`() {
        val meta = application.all("meta-data").single { it.getAttributeNS(ns, "name") == "firebase_messaging_notification_delegation_enabled" }
        assertEquals("false", meta.getAttributeNS(ns, "value"))
    }

    @Test
    fun `WorkManager's default initializer is removed so the Hilt factory is used`() {
        val provider = application.all("provider").single { it.getAttributeNS(ns, "name") == "androidx.startup.InitializationProvider" }
        val removed = provider.all("meta-data").single { it.getAttributeNS(ns, "name") == "androidx.work.WorkManagerInitializer" }
        assertEquals("remove", removed.getAttributeNS("http://schemas.android.com/tools", "node"))
        assertTrue(File("src/main/kotlin/io/github/darkpandawarrior/threatwatch/ThreatWatchApp.kt").readText().contains("Configuration.Provider"))
    }
}
