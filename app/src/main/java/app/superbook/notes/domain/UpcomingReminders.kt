package app.superbook.notes.domain

import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules

enum class UpcomingReminderKind {
    NOTE,
    COUNTDOWN,
    DAILY,
}

data class UpcomingReminderItem(
    val id: String,
    val kind: UpcomingReminderKind,
    val fireAt: Long,
    val title: String,
    val titleHidden: Boolean,
    val noteUuid: String? = null,
    val countdownUuid: String? = null,
    val canOpen: Boolean = false,
)

object UpcomingReminders {
    const val TITLE = "即将到来的提醒"
    const val ENTRY = "即将到来的提醒"
    const val EMPTY_TITLE = "没有即将到来的提醒"
    const val EMPTY_BODY = "笔记提醒和倒数日提醒会出现在这里。已经结束的一次性提醒不会列出。"
    const val DELIVERY_NOTICE = "安排成功不等于保证送达。系统省电策略可能推迟或拦住提醒。"
    const val GENERIC_NOTE = "笔记提醒"
    const val GENERIC_COUNTDOWN = "倒数日提醒"
    const val DAILY_TITLE = "每日写作提醒"
    const val LOCKED_OPEN = "请先解锁后再打开。"

    fun hidesNoteTitle(appLockOn: Boolean, notebookLocked: Boolean): Boolean =
        appLockOn || notebookLocked

    fun hidesCountdownTitle(appLockOn: Boolean): Boolean = appLockOn

    fun collect(
        reminders: List<ReminderEntity>,
        notes: Map<String, NoteEntity>,
        countdowns: Map<String, CountdownEntity>,
        noteTitle: (NoteEntity) -> String,
        notebookLocked: (NoteEntity) -> Boolean,
        appLockOn: Boolean,
        now: Long,
    ): List<UpcomingReminderItem> {
        val items = mutableListOf<UpcomingReminderItem>()
        reminders.filter { it.enabled }.forEach { reminder ->
            when (reminder.type) {
                ReminderTypes.TEST -> Unit
                ReminderTypes.DAILY_WRITE -> {
                    val fireAt = reminder.eventAt.takeIf { it > now }
                        ?: ReminderMath.nextDaily(
                            hourOf(reminder.eventAt),
                            minuteOf(reminder.eventAt),
                            now,
                        )
                    items += UpcomingReminderItem(
                        id = reminder.uuid,
                        kind = UpcomingReminderKind.DAILY,
                        fireAt = fireAt,
                        title = DAILY_TITLE,
                        titleHidden = false,
                    )
                }
                ReminderTypes.COUNTDOWN -> {
                    val countdownId = CountdownReminderMath.countdownUuid(reminder.uuid) ?: return@forEach
                    val countdown = countdowns[countdownId] ?: return@forEach
                    val fireAt = nextCountdownFire(reminder, countdown, now) ?: return@forEach
                    val hidden = hidesCountdownTitle(appLockOn)
                    items += UpcomingReminderItem(
                        id = reminder.uuid,
                        kind = UpcomingReminderKind.COUNTDOWN,
                        fireAt = fireAt,
                        title = if (hidden) GENERIC_COUNTDOWN else countdown.title.trim().ifBlank { "未命名日子" },
                        titleHidden = hidden,
                        countdownUuid = countdown.uuid,
                        canOpen = true,
                    )
                }
                else -> {
                    val noteId = reminder.noteUuid ?: return@forEach
                    val note = notes[noteId] ?: return@forEach
                    if (note.deletedAt != null) return@forEach
                    val fireAt = nextNoteFire(reminder, now) ?: return@forEach
                    val locked = notebookLocked(note)
                    val hidden = hidesNoteTitle(appLockOn, locked)
                    items += UpcomingReminderItem(
                        id = reminder.uuid,
                        kind = UpcomingReminderKind.NOTE,
                        fireAt = fireAt,
                        title = if (hidden) GENERIC_NOTE else noteTitle(note).ifBlank { GENERIC_NOTE },
                        titleHidden = hidden,
                        noteUuid = note.uuid,
                        canOpen = !locked,
                    )
                }
            }
        }
        return items.sortedBy { it.fireAt }
    }

    fun nextNoteFire(reminder: ReminderEntity, now: Long): Long? {
        if (reminder.repeatRule == RepeatRules.NONE &&
            ReminderMath.oneShotExpired(reminder.eventAt, reminder.leadTimeMinutes, reminder.repeatRule, now)
        ) {
            return null
        }
        val nextEvent = ReminderMath.nextEventToFire(
            reminder.eventAt,
            reminder.leadTimeMinutes,
            reminder.repeatRule,
            now,
        ) ?: return null
        return ReminderMath.fireAt(nextEvent, reminder.leadTimeMinutes)
    }

    private fun nextCountdownFire(reminder: ReminderEntity, countdown: CountdownEntity, now: Long): Long? {
        if (reminder.eventAt > now) return reminder.eventAt
        return CountdownReminderMath.nextFireAt(countdown, now)
    }

    private fun hourOf(time: Long): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = time }.get(java.util.Calendar.HOUR_OF_DAY)

    private fun minuteOf(time: Long): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = time }.get(java.util.Calendar.MINUTE)
}
