package io.github.darkpandawarrior.threatwatch.core.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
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

    @Test
    fun `the later choices default to off, the feed and a one minute lock`() =
        runTest {
            val prefs = settings().prefs.first()
            assertEquals(false, prefs.wallpaperColors)
            assertEquals(false, prefs.compactCards)
            assertEquals(false, prefs.reduceMotion)
            assertEquals(null, prefs.startScreen)
            assertEquals(false, prefs.appLock)
            assertEquals(60, prefs.lockAfterSeconds)
        }

    @Test
    fun `every choice is still there for the next process`() =
        runTest {
            val file = tmp.root.resolve("kept.preferences_pb")
            val firstProcess = CoroutineScope(coroutineContext + Job())
            AppSettings(PreferenceDataStoreFactory.create(scope = firstProcess) { file }).apply {
                setWallpaperColors(true)
                setCompactCards(true)
                setReduceMotion(true)
                setStartScreen("Subscriptions")
                setAppLock(true)
                setLockAfterSeconds(0)
            }
            firstProcess.coroutineContext.job.cancelAndJoin()

            val read = AppSettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { file }).prefs.first()

            val expected =
                AppPrefs(
                    themeMode = null,
                    onboardingSeen = false,
                    wallpaperColors = true,
                    compactCards = true,
                    reduceMotion = true,
                    startScreen = "Subscriptions",
                    appLock = true,
                    lockAfterSeconds = 0,
                )
            assertEquals(expected, read)
        }
}
