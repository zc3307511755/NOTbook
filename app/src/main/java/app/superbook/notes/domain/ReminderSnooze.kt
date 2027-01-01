package app.superbook.notes.domain

import kotlinx.serialization.Serializable

@Serializable
data class ReminderSnoozeRecord(
    val reminderUuid: String,
    val fireAt: Long,
    val originalRequestCode: Int,
    val notifyId: Int,
    val type: String,
    val noteUuid: String? = null,
    val countdownUuid: String? = null,
)

object ReminderSnooze {
    const val TEN_MINUTES = 10
    const val ONE_HOUR = 60
    const val ACTION_LABEL_TEN = "10 分钟后"
    const val ACTION_LABEL_HOUR = "1 小时后"
    const val GENERIC_NOTE_TITLE = "笔记提醒"
    const val GENERIC_NOTE_TEXT = "点击打开这条笔记"
    const val SCHEDULE_NOTICE = "稍后提醒已安排。系统省电策略可能影响送达，安排成功也不保证一定会出现。"

    fun delayMs(minutes: Int): Long = minutes.coerceAtLeast(1) * 60_000L

    fun isSupportedDelay(minutes: Int): Boolean = minutes == TEN_MINUTES || minutes == ONE_HOUR

    fun snoozeRequestCode(reminderUuid: String): Int =
        (reminderUuid.hashCode() and 0x7fffffff) % 1_000_000 + 2_200_000

    fun actionRequestCode(notifyId: Int, minutes: Int): Int =
        (notifyId and 0x0fffffff) + if (minutes == ONE_HOUR) 3_100_000 else 3_000_000

    fun hidesNoteContent(appLockOn: Boolean, notebookLocked: Boolean): Boolean =
        appLockOn || notebookLocked

    fun noteTitle(privateTitle: String?, hideContent: Boolean): String {
        if (hideContent || privateTitle.isNullOrBlank()) return GENERIC_NOTE_TITLE
        return privateTitle.take(16)
    }

    fun noteText(hideContent: Boolean): String =
        if (hideContent) GENERIC_NOTE_TEXT else "点击打开这条笔记。系统优化可能影响提醒送达。"

    fun actionLabels(): List<String> = listOf(ACTION_LABEL_TEN, ACTION_LABEL_HOUR)

    fun fireAt(now: Long, minutes: Int): Long = now + delayMs(minutes)
}
