package app.superbook.notes

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.reminder.ReminderAlarmReceiver
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderNotificationTest {
    @Test
    fun silentWhenPermissionDenied() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(ReminderAlarmReceiver.notificationsAllowed(app))
    }

    @Test
    fun silentWhenAppNotificationsOff() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(NotificationManager::class.java)
        shadowOf(nm).setNotificationsEnabled(false)
        assertFalse(ReminderAlarmReceiver.notificationsAllowed(app))
    }

    @Test
    fun silentWhenReminderChannelOff() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(NotificationManager::class.java)
        shadowOf(nm).setNotificationsEnabled(true)
        nm.createNotificationChannel(
            NotificationChannel(
                ReminderAlarmReceiver.CHANNEL,
                "提醒",
                NotificationManager.IMPORTANCE_NONE,
            ),
        )
        assertFalse(ReminderAlarmReceiver.notificationsAllowed(app))
    }

    @Test
    fun allowedWhenPermissionAndAppSettingOn() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(NotificationManager::class.java)
        shadowOf(nm).setNotificationsEnabled(true)
        ReminderAlarmReceiver.ensureChannel(app)
        assertTrue(ReminderAlarmReceiver.notificationsAllowed(app))
    }
}
