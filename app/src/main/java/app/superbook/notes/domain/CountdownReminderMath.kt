package app.superbook.notes.domain

import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.repo.RepeatRules
import java.util.Calendar

object CountdownReminderMath {
    const val REMINDER_HOUR = 9
    const val ID_PREFIX = "countdown:"
    const val GENERIC_TITLE = "倒数日提醒"
    const val GENERIC_TEXT = "点击打开应用查看"

    fun reminderUuid(countdownUuid: String): String = ID_PREFIX + countdownUuid

    fun countdownUuid(reminderUuid: String): String? {
        if (!reminderUuid.startsWith(ID_PREFIX)) return null
        return reminderUuid.removePrefix(ID_PREFIX).takeIf { it.isNotBlank() }
    }

    fun requestCode(countdownUuid: String): Int =
        (countdownUuid.hashCode() and 0x7fffffff) % 1_000_000 + 1_200_000

    fun repeatRule(repeatYearly: Boolean): String =
        if (repeatYearly) RepeatRules.YEARLY else RepeatRules.NONE

    fun fireAtOnDay(dayMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = CountdownMath.startOfDay(dayMillis)
            set(Calendar.HOUR_OF_DAY, REMINDER_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun occurrenceDay(countdown: CountdownEntity, now: Long): Long {
        return if (countdown.repeatYearly) {
            yearlyOccurrenceOnOrAfter(countdown.eventAt, now)
        } else {
            CountdownMath.startOfDay(countdown.eventAt)
        }
    }

    fun nextFireAt(countdown: CountdownEntity, now: Long = System.currentTimeMillis()): Long? {
        val today = CountdownMath.startOfDay(now)
        val day = occurrenceDay(countdown, now)
        val fire = fireAtOnDay(day)
        if (fire > now) return fire
        if (day == today) return now + 60_000L
        if (!countdown.repeatYearly) return null
        val nextYear = yearlyOccurrenceOnOrAfter(countdown.eventAt, today + 86_400_000L)
        return fireAtOnDay(nextYear)
    }

    fun notificationTitle(privateTitle: String, appLockOn: Boolean): String {
        if (appLockOn) return GENERIC_TITLE
        val trimmed = privateTitle.trim().ifBlank { "未命名日子" }
        return trimmed.take(16)
    }

    fun notificationText(appLockOn: Boolean): String =
        if (appLockOn) GENERIC_TEXT else "今天是这个日子。系统优化可能影响提醒送达。"

    private fun yearlyOccurrenceOnOrAfter(eventAt: Long, now: Long): Long {
        val src = Calendar.getInstance().apply { timeInMillis = eventAt }
        val today = CountdownMath.startOfDay(now)
        val cal = Calendar.getInstance().apply {
            timeInMillis = today
            set(Calendar.MONTH, src.get(Calendar.MONTH))
            set(
                Calendar.DAY_OF_MONTH,
                src.get(Calendar.DAY_OF_MONTH).coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)),
            )
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis < today) cal.add(Calendar.YEAR, 1)
        return cal.timeInMillis
    }
}
