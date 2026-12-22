package io.github.darkpandawarrior.threatwatch.core.data.settings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DamagedSettingsTest {
    @Test
    fun `a damaged settings file reads as defaults with the app lock on`() {
        val context = RuntimeEnvironment.getApplication()
        val folder = File(context.filesDir, "datastore")
        folder.mkdirs()
        File(folder, "settings.preferences_pb").writeText("not a preferences file")

        val prefs = runBlocking { AppSettings(context).prefs.first() }

        // Whether the lock was on is lost with the file, so it is taken to have been.
        assertEquals(AppPrefs(themeMode = null, onboardingSeen = false, appLock = true), prefs)
    }
}
