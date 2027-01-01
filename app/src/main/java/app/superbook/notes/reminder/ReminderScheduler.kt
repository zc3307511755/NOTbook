package app.superbook.notes.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.domain.CountdownReminderMath
import app.superbook.notes.domain.ReminderMath
import app.superbook.notes.domain.ReminderSnooze
import app.superbook.notes.domain.ReminderSnoozeRecord

class ReminderScheduler(
    private val context: Context,
    private val repo: NotesRepository,
    private val settings: SettingsStore? = null,
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun rescheduleAll() {
        var scheduled = 0
        var failed = 0
        repo.allReminders().forEach { reminder ->
            val note = reminder.noteUuid?.let { repo.getNote(it) }
            val trashed = reminder.noteUuid != null && (note == null || note.deletedAt != null)
            val countdownMissing = reminder.type == ReminderTypes.COUNTDOWN &&
                CountdownReminderMath.countdownUuid(reminder.uuid)?.let { repo.getCountdown(it) } == null
            if (reminder.enabled && !trashed && !countdownMissing) {
                val ok = schedule(reminder)
                if (ok) scheduled++ else failed++
            } else {
                cancel(reminder.requestCode)
            }
        }
        val result = if (failed == 0) {
            "已重新安排 $scheduled 条提醒。系统省电策略可能影响送达。"
        } else {
            "已安排 $scheduled 条提醒，$failed 条未能登记。系统省电策略可能影响送达。"
        }
        settings?.recordScheduleResult(result)
        rescheduleSnoozes()
    }

    suspend fun rescheduleSnoozes() {
        val store = settings ?: return
        val now = System.currentTimeMillis()
        store.reminderSnoozes().forEach { record ->
            val reminder = repo.allReminders().firstOrNull { it.uuid == record.reminderUuid }
            val note = record.noteUuid?.let { repo.getNote(it) }
            val trashed = record.noteUuid != null && (note == null || note.deletedAt != null)
            val countdownMissing = record.type == ReminderTypes.COUNTDOWN &&
                (record.countdownUuid == null || repo.getCountdown(record.countdownUuid) == null)
            if (reminder == null || trashed || countdownMissing || record.fireAt <= now) {
                cancelSnoozeAlarm(record.reminderUuid)
                store.removeReminderSnooze(record.reminderUuid)
            } else {
                scheduleSnoozeAlarm(record)
            }
        }
    }

    suspend fun scheduleSnooze(reminderUuid: String, delayMinutes: Int, notifyId: Int): Boolean {
        if (!ReminderSnooze.isSupportedDelay(delayMinutes)) return false
        val reminder = repo.allReminders().firstOrNull { it.uuid == reminderUuid } ?: return false
        val note = reminder.noteUuid?.let { repo.getNote(it) }
        if (reminder.noteUuid != null && (note == null || note.deletedAt != null)) return false
        if (reminder.type == ReminderTypes.DAILY_WRITE && settings?.current()?.dailyReminderEnabled == false) {
            return false
        }
        val countdownUuid = if (reminder.type == ReminderTypes.COUNTDOWN) {
            CountdownReminderMath.countdownUuid(reminder.uuid)
        } else {
            null
        }
        if (reminder.type == ReminderTypes.COUNTDOWN && countdownUuid?.let { repo.getCountdown(it) } == null) {
            return false
        }
        val record = ReminderSnoozeRecord(
            reminderUuid = reminder.uuid,
            fireAt = ReminderSnooze.fireAt(System.currentTimeMillis(), delayMinutes),
            originalRequestCode = reminder.requestCode,
            notifyId = notifyId,
            type = reminder.type,
            noteUuid = reminder.noteUuid,
            countdownUuid = countdownUuid,
        )
        settings?.saveReminderSnooze(record)
        val ok = scheduleSnoozeAlarm(record)
        if (ok) settings?.recordScheduleResult(ReminderSnooze.SCHEDULE_NOTICE)
        return ok
    }

    private fun scheduleSnoozeAlarm(record: ReminderSnoozeRecord): Boolean {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_REMINDER_ID, record.reminderUuid)
            putExtra(EXTRA_NOTE_ID, record.noteUuid)
            putExtra(EXTRA_TYPE, record.type)
            putExtra(EXTRA_SNOOZE, true)
            putExtra(EXTRA_NOTIFY_ID, record.notifyId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ReminderSnooze.snoozeRequestCode(record.reminderUuid),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val whenAt = record.fireAt.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, whenAt, pi)
            }
            true
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun cancelSnoozeAlarm(reminderUuid: String) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply { action = ACTION_FIRE }
        val pi = PendingIntent.getBroadcast(
            context,
            ReminderSnooze.snoozeRequestCode(reminderUuid),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pi)
    }

    suspend fun cancelWithSnooze(requestCode: Int) {
        cancel(requestCode)
        settings?.removeReminderSnoozesByRequestCode(requestCode)?.forEach { record ->
            cancelSnoozeAlarm(record.reminderUuid)
        }
    }

    suspend fun clearSnooze(reminderUuid: String) {
        cancelSnoozeAlarm(reminderUuid)
        settings?.removeReminderSnooze(reminderUuid)
    }

    suspend fun scheduleTestReminder(delayMs: Long = 60_000L): String {
        val triggerAt = System.currentTimeMillis() + delayMs
        val reminder = ReminderEntity(
            uuid = ReminderMath.TEST_REMINDER_ID,
            noteUuid = null,
            type = ReminderTypes.TEST,
            eventAt = triggerAt,
            leadTimeMinutes = 0,
            repeatRule = "NONE",
            enabled = true,
            requestCode = ReminderMath.TEST_REQUEST_CODE,
            updatedAt = System.currentTimeMillis(),
        )
        val ok = schedule(reminder, persist = false)
        val result = if (ok) {
            "测试提醒已安排，大约 1 分钟后尝试送达。这不保证一定会出现。"
        } else {
            "测试提醒未能登记。请检查通知和精确闹钟权限。"
        }
        settings?.recordScheduleResult(result)
        return result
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

    suspend fun schedule(reminder: ReminderEntity, persist: Boolean = true): Boolean {
        if (!reminder.enabled) {
            cancel(reminder.requestCode)
            return true
        }
        val now = System.currentTimeMillis()
        var scheduled = reminder
        val triggerAt = when (reminder.type) {
            ReminderTypes.DAILY_WRITE, ReminderTypes.TEST -> reminder.eventAt
            ReminderTypes.COUNTDOWN -> {
                val countdownId = CountdownReminderMath.countdownUuid(reminder.uuid)
                val countdown = countdownId?.let { repo.getCountdown(it) }
                if (countdown == null) {
                    if (persist) repo.upsertReminder(reminder.copy(enabled = false, updatedAt = now))
                    cancel(reminder.requestCode)
                    return false
                }
                val next = CountdownReminderMath.nextFireAt(countdown, now)
                if (next == null) {
                    if (persist) repo.upsertReminder(reminder.copy(enabled = false, updatedAt = now))
                    cancel(reminder.requestCode)
                    settings?.recordScheduleResult("有一条倒数日提醒已过期，没有重新安排")
                    return false
                }
                if (next != reminder.eventAt) {
                    scheduled = reminder.copy(
                        eventAt = next,
                        repeatRule = CountdownReminderMath.repeatRule(countdown.repeatYearly),
                        updatedAt = now,
                    )
                    if (persist) repo.upsertReminder(scheduled)
                }
                next
            }
            else -> {
                val nextEvent = ReminderMath.nextEventToFire(
                    reminder.eventAt,
                    reminder.leadTimeMinutes,
                    reminder.repeatRule,
                    now,
                )
                if (nextEvent == null) {
                    if (persist) repo.upsertReminder(reminder.copy(enabled = false, updatedAt = now))
                    cancel(reminder.requestCode)
                    settings?.recordScheduleResult("有一条提醒已过期，没有重新安排")
                    return false
                }
                if (nextEvent != reminder.eventAt) {
                    scheduled = reminder.copy(eventAt = nextEvent, updatedAt = now)
                    if (persist) repo.upsertReminder(scheduled)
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
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, whenAt, pi)
            }
            if (persist) settings?.recordScheduleResult("提醒已安排。系统省电策略可能影响送达。")
            true
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
            if (persist) settings?.recordScheduleResult("精确闹钟不可用，已改用非精确安排。提醒可能被推迟。")
            true
        } catch (t: Exception) {
            settings?.recordScheduleResult("提醒登记失败：${t.message ?: "未知错误"}")
            false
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
        const val EXTRA_SNOOZE = "snooze"
        const val EXTRA_NOTIFY_ID = "notify_id"
        const val EXTRA_SNOOZE_MINUTES = "snooze_minutes"
    }
}
