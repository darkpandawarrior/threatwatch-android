package io.github.darkpandawarrior.threatwatch

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.PermissionStatus
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the privacy page says about each permission. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PermissionRowsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val notifications = app.getSystemService(NotificationManager::class.java)

    private fun status(name: String) = permissionRows(app).single { it.name == name }.status

    private fun channel(importance: Int) =
        notifications.createNotificationChannel(NotificationChannel(ThreatWatchChannels.ALERTS, "Alerts", importance))

    @Test
    fun `every catalogued permission has a row with a title and a reason`() {
        val rows = permissionRows(app)
        assertEquals(PermissionCatalog.entries(app.packageName).map { it.name }, rows.map { it.name })
        assertTrue(rows.all { it.title.isNotBlank() && it.reason.isNotBlank() })
    }

    @Test
    fun `notifications show off, allowed and blocked`() {
        channel(NotificationManager.IMPORTANCE_HIGH)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(PermissionStatus.Off, status(Manifest.permission.POST_NOTIFICATIONS))

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(PermissionStatus.Allowed, status(Manifest.permission.POST_NOTIFICATIONS))

        channel(NotificationManager.IMPORTANCE_HIGH)
        notifications.deleteNotificationChannel(ThreatWatchChannels.ALERTS)
        shadowOf(notifications).setNotificationsEnabled(false)
        assertEquals(PermissionStatus.Blocked, status(Manifest.permission.POST_NOTIFICATIONS))
    }

    @Test
    @Config(sdk = [30])
    fun `before Android 13 notifications follow the app switch`() {
        assertEquals(PermissionStatus.Allowed, status(Manifest.permission.POST_NOTIFICATIONS))
        shadowOf(notifications).setNotificationsEnabled(false)
        assertEquals(PermissionStatus.Blocked, status(Manifest.permission.POST_NOTIFICATIONS))
    }

    @Test
    @Config(sdk = [26])
    fun `a permission this Android version does not have says so`() {
        assertEquals(PermissionStatus.NotUsed, status(Manifest.permission.USE_BIOMETRIC))
        assertEquals(PermissionStatus.NotUsed, status(Manifest.permission.FOREGROUND_SERVICE))
    }

    @Test
    fun `an install-time permission follows what the system granted`() {
        shadowOf(app).grantPermissions(Manifest.permission.INTERNET)
        assertEquals(PermissionStatus.Allowed, status(Manifest.permission.INTERNET))
    }
}
