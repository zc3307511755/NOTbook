package app.superbook.notes.reminder

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.domain.ReminderMath
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReminderDiagnosticSnapshot(
    val notificationsAllowed: Boolean,
    val channelEnabled: Boolean,
    val exactAlarmsAllowed: Boolean,
    val nextReminderAt: Long?,
    val pendingReschedule: Boolean,
    val lastScheduleResult: String,
    val lastScheduleAt: Long?,
) {
    fun nextReminderLabel(): String {
        val at = nextReminderAt ?: return "当前没有待触发的提醒"
        return SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(Date(at))
    }
}

object ReminderDiagnostics {
    suspend fun snapshot(
        context: Context,
        repo: NotesRepository,
        scheduler: ReminderScheduler,
        lastScheduleResult: String,
        lastScheduleAt: Long?,
    ): ReminderDiagnosticSnapshot {
        val notificationsAllowed = ReminderAlarmReceiver.notificationsAllowed(context) ||
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        val channelEnabled = channelEnabled(context)
        val now = System.currentTimeMillis()
        val enabled = repo.enabledReminders()
        val next = enabled.mapNotNull { reminder ->
            val note = reminder.noteUuid?.let { repo.getNote(it) }
            if (reminder.noteUuid != null && (note == null || note.deletedAt != null)) return@mapNotNull null
            if (reminder.type == ReminderTypes.COUNTDOWN) {
                val countdownId = app.superbook.notes.domain.CountdownReminderMath.countdownUuid(reminder.uuid)
                if (countdownId == null || repo.getCountdown(countdownId) == null) return@mapNotNull null
                return@mapNotNull reminder.eventAt.takeIf { it > now }
            }
            when (reminder.type) {
                ReminderTypes.DAILY_WRITE -> reminder.eventAt.takeIf { it > now } ?: reminder.eventAt
                ReminderTypes.TEST -> reminder.eventAt.takeIf { it > now }
                else -> ReminderMath.nextEventToFire(
                    reminder.eventAt,
                    reminder.leadTimeMinutes,
                    reminder.repeatRule,
                    now,
                )?.let { ReminderMath.fireAt(it, reminder.leadTimeMinutes) }
            }
        }.minOrNull()
        val pending = enabled.any { reminder ->
            reminder.noteUuid != null && repo.getNote(reminder.noteUuid)?.deletedAt != null
        }
        return ReminderDiagnosticSnapshot(
            notificationsAllowed = notificationsAllowed && ReminderAlarmReceiver.notificationsAllowed(context),
            channelEnabled = channelEnabled,
            exactAlarmsAllowed = scheduler.exactAlarmsAllowed(),
            nextReminderAt = next,
            pendingReschedule = pending,
            lastScheduleResult = lastScheduleResult.ifBlank { "还没有安排记录" },
            lastScheduleAt = lastScheduleAt,
        )
    }

    fun channelEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(ReminderAlarmReceiver.CHANNEL) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }
}
