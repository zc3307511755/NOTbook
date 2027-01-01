package app.superbook.notes.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.superbook.notes.MainActivity
import app.superbook.notes.R
import app.superbook.notes.SuperbookApp
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.domain.CountdownReminderMath
import app.superbook.notes.domain.ReminderMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SuperbookApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminderId = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID) ?: return@launch
                if (reminderId == ReminderMath.TEST_REMINDER_ID) {
                    showTest(context)
                    return@launch
                }
                val reminder = app.container.repo.allReminders().firstOrNull { it.uuid == reminderId } ?: return@launch
                if (!reminder.enabled) return@launch
                if (reminder.type == ReminderTypes.DAILY_WRITE && !app.container.settings.current().dailyReminderEnabled) {
                    return@launch
                }
                val note = reminder.noteUuid?.let { app.container.repo.getNote(it) }
                if (reminder.noteUuid != null && (note == null || note.deletedAt != null)) return@launch
                val countdownId = if (reminder.type == ReminderTypes.COUNTDOWN) {
                    CountdownReminderMath.countdownUuid(reminder.uuid)
                } else {
                    null
                }
                val countdown = countdownId?.let { app.container.repo.getCountdown(it) }
                if (reminder.type == ReminderTypes.COUNTDOWN && countdown == null) {
                    app.container.repo.deleteReminder(reminder.uuid)
                    app.container.scheduler.cancel(reminder.requestCode)
                    return@launch
                }
                val notified = show(context, app, reminder.noteUuid, reminder.type, countdownId)
                if (!notified && reminder.type != ReminderTypes.DAILY_WRITE && reminder.repeatRule == "NONE") {
                    return@launch
                }
                if (reminder.type == ReminderTypes.COUNTDOWN) {
                    if (countdown?.repeatYearly == true) {
                        val next = reminder.copy(
                            eventAt = CountdownReminderMath.nextFireAt(countdown, System.currentTimeMillis() + 1_000L)
                                ?: reminder.eventAt,
                            updatedAt = System.currentTimeMillis(),
                        )
                        app.container.repo.upsertReminder(next)
                        app.container.scheduler.schedule(next)
                    } else {
                        val done = reminder.copy(enabled = false, updatedAt = System.currentTimeMillis())
                        app.container.repo.upsertReminder(done)
                        app.container.scheduler.cancel(done.requestCode)
                    }
                } else if (reminder.type == ReminderTypes.DAILY_WRITE) {
                    val settings = app.container.settings.current()
                    val next = reminder.copy(eventAt = ReminderMath.nextDaily(settings.dailyReminderHour, settings.dailyReminderMinute))
                    app.container.repo.upsertReminder(next)
                    app.container.scheduler.schedule(next)
                } else if (reminder.repeatRule != "NONE") {
                    val nextEvent = ReminderMath.nextEventToFire(
                        reminder.eventAt,
                        reminder.leadTimeMinutes,
                        reminder.repeatRule,
                        System.currentTimeMillis(),
                    ) ?: ReminderMath.advance(reminder.eventAt, reminder.repeatRule)
                    val next = reminder.copy(eventAt = nextEvent, updatedAt = System.currentTimeMillis())
                    app.container.repo.upsertReminder(next)
                    app.container.scheduler.schedule(next)
                } else {
                    val done = reminder.copy(enabled = false, updatedAt = System.currentTimeMillis())
                    app.container.repo.upsertReminder(done)
                    app.container.scheduler.cancel(done.requestCode)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun showTest(context: Context): Boolean {
        if (!notificationsAllowed(context)) return false
        ensureChannel(context)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            ReminderMath.TEST_REQUEST_CODE,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_shortcut_todo)
            .setContentTitle("测试提醒")
            .setContentText("这是一条测试提醒。系统优化可能影响送达。")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ReminderMath.TEST_REQUEST_CODE, notification)
        return true
    }

    private suspend fun show(
        context: Context,
        app: SuperbookApp,
        noteUuid: String?,
        type: String,
        countdownUuid: String? = null,
    ): Boolean {
        if (!notificationsAllowed(context)) return false
        ensureChannel(context)
        if (!notificationsAllowed(context)) return false
        val title: String
        val text: String
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (noteUuid != null) {
                data = android.net.Uri.parse("superbook://note/$noteUuid")
                putExtra("note_uuid", noteUuid)
            } else if (!countdownUuid.isNullOrBlank()) {
                data = android.net.Uri.parse("superbook://countdown/$countdownUuid")
                putExtra("countdown_uuid", countdownUuid)
                putExtra("open_countdown", true)
            }
        }
        val notifyId: Int
        if (type == ReminderTypes.DAILY_WRITE) {
            title = "该写点什么了"
            text = "花一分钟记下今天。系统优化可能影响提醒送达。"
            notifyId = "daily".hashCode()
        } else if (type == ReminderTypes.COUNTDOWN) {
            val appLockOn = app.container.settings.lockEnabled()
            val countdown = countdownUuid?.let { app.container.repo.getCountdown(it) }
            title = CountdownReminderMath.notificationTitle(countdown?.title.orEmpty(), appLockOn)
            text = CountdownReminderMath.notificationText(appLockOn)
            notifyId = CountdownReminderMath.requestCode(countdownUuid ?: "countdown")
        } else {
            val note = noteUuid?.let { app.container.repo.getNote(it) }
            val appLocked = app.container.settings.lockEnabled() && !app.container.session.appUnlocked
            val notebookLocked = note?.encrypted == true &&
                note.notebookUuid?.let { !app.container.session.isNotebookUnlocked(it) } != false
            title = if (note == null || appLocked || notebookLocked) {
                "笔记提醒"
            } else {
                app.container.repo.displayTitle(note).take(16)
            }
            text = "点击打开这条笔记"
            notifyId = (noteUuid ?: "daily").hashCode()
        }
        val pi = PendingIntent.getActivity(
            context,
            notifyId,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_shortcut_todo)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifyId, notification)
        return true
    }

    companion object {
        const val CHANNEL = "reminders"

        fun notificationsAllowed(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = nm.getNotificationChannel(CHANNEL)
                if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
            }
            return true
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, context.getString(R.string.notification_channel_reminders), NotificationManager.IMPORTANCE_HIGH)
                )
            }
        }
    }
}
