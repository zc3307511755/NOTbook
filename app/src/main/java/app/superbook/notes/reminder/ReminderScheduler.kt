package app.superbook.notes.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.domain.ReminderMath

class ReminderScheduler(
    private val context: Context,
    private val repo: NotesRepository,
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun rescheduleAll() {
        repo.allReminders().forEach { reminder ->
            val note = reminder.noteUuid?.let { repo.getNote(it) }
            val trashed = reminder.noteUuid != null && (note == null || note.deletedAt != null)
            if (reminder.enabled && !trashed) schedule(reminder) else cancel(reminder.requestCode)
        }
    }

    fun exactAlarmsAllowed(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun exactAlarmSettingsIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    suspend fun schedule(reminder: ReminderEntity) {
        if (!reminder.enabled) {
            cancel(reminder.requestCode)
            return
        }
        val now = System.currentTimeMillis()
        var scheduled = reminder
        val triggerAt = when (reminder.type) {
            ReminderTypes.DAILY_WRITE -> reminder.eventAt
            else -> {
                val nextEvent = ReminderMath.nextEventToFire(
                    reminder.eventAt,
                    reminder.leadTimeMinutes,
                    reminder.repeatRule,
                    now,
                )
                if (nextEvent == null) {
                    repo.upsertReminder(reminder.copy(enabled = false, updatedAt = now))
                    cancel(reminder.requestCode)
                    return
                }
                if (nextEvent != reminder.eventAt) {
                    scheduled = reminder.copy(eventAt = nextEvent, updatedAt = now)
                    repo.upsertReminder(scheduled)
                }
                ReminderMath.fireAt(nextEvent, reminder.leadTimeMinutes)
            }
        }
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_REMINDER_ID, scheduled.uuid)
            putExtra(EXTRA_NOTE_ID, scheduled.noteUuid)
            putExtra(EXTRA_TYPE, scheduled.type)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            scheduled.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val whenAt = triggerAt.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, whenAt, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
        }
    }

    fun cancel(requestCode: Int) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply { action = ACTION_FIRE }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pi)
    }

    companion object {
        const val ACTION_FIRE = "app.superbook.notes.REMINDER_FIRE"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_NOTE_ID = "note_id"
        const val EXTRA_TYPE = "type"
    }
}
