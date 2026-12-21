package io.github.darkpandawarrior.threatwatch.core.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals

class AppSettingsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.settings(name: String = "s.preferences_pb") =
        AppSettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve(name) })

    @Test
    fun `a fresh install has no theme chosen and the intro unseen`() =
        runTest {
            assertEquals(AppPrefs(themeMode = null, onboardingSeen = false), settings().prefs.first())
        }

    @Test
    fun `the theme choice and the intro flag are stored independently`() =
        runTest {
            val s = settings()
            s.setThemeMode("Light")
            assertEquals(AppPrefs("Light", false), s.prefs.first())
            s.setOnboardingSeen(true)
            assertEquals(AppPrefs("Light", true), s.prefs.first())
            s.setOnboardingSeen(false)
            assertEquals(AppPrefs("Light", false), s.prefs.first())
        }
}
