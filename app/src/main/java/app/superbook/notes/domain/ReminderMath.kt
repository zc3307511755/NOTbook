package app.superbook.notes.domain

import app.superbook.notes.data.repo.RepeatRules
import java.util.Calendar

object ReminderMath {
    fun fireAt(eventAt: Long, leadTimeMinutes: Int): Long =
        eventAt - leadTimeMinutes * 60_000L

    fun oneShotExpired(eventAt: Long, leadTimeMinutes: Int, repeatRule: String, now: Long): Boolean {
        if (repeatRule != RepeatRules.NONE) return false
        return fireAt(eventAt, leadTimeMinutes) <= now
    }

    fun nextEventAt(eventAt: Long, repeatRule: String, now: Long = System.currentTimeMillis()): Long {
        if (repeatRule == RepeatRules.NONE) return eventAt
        var next = eventAt
        var guard = 0
        while (next <= now && guard < 4000) {
            next = advance(next, repeatRule)
            guard++
        }
        return next
    }

    fun nextEventToFire(
        eventAt: Long,
        leadTimeMinutes: Int,
        repeatRule: String,
        now: Long = System.currentTimeMillis(),
    ): Long? {
        if (repeatRule == RepeatRules.NONE) {
            return eventAt.takeIf { fireAt(it, leadTimeMinutes) > now }
        }
        var next = eventAt
        var guard = 0
        while (fireAt(next, leadTimeMinutes) <= now && guard < 4000) {
            next = advance(next, repeatRule)
            guard++
        }
        return next
    }

    fun advance(eventAt: Long, repeatRule: String): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = eventAt }
        when (repeatRule) {
            RepeatRules.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
            RepeatRules.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            RepeatRules.MONTHLY -> cal.add(Calendar.MONTH, 1)
            RepeatRules.YEARLY -> cal.add(Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun nextDaily(hour: Int, minute: Int, now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun requestCodeForNote(noteUuid: String): Int =
        (noteUuid.hashCode() and 0x7fffffff) % 1_000_000 + 200_000

    const val DAILY_REQUEST_CODE = 100_001
    const val TEST_REQUEST_CODE = 100_002
    const val TEST_REMINDER_ID = "superbook-test-reminder"
}

object CountdownMath {
    fun daysBetween(eventAt: Long, now: Long, countDown: Boolean, repeatYearly: Boolean): Int {
        val target = if (repeatYearly) nextYearly(eventAt, now, countDown) else eventAt
        val start = startOfDay(now)
        val end = startOfDay(target)
        val diff = ((end - start) / 86_400_000L).toInt()
        return if (countDown) diff else -diff
    }

    fun wording(days: Int, countDown: Boolean): String {
        val suffix = when {
            countDown && days < 0 -> " 天前"
            countDown -> " 天后"
            else -> " 天了"
        }
        return kotlin.math.abs(days).toString() + suffix
    }

    fun nextYearly(eventAt: Long, now: Long, countDown: Boolean): Long {
        val src = Calendar.getInstance().apply { timeInMillis = eventAt }
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.MONTH, src.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, src.get(Calendar.DAY_OF_MONTH).coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (countDown && cal.timeInMillis < startOfDay(now)) cal.add(Calendar.YEAR, 1)
        if (!countDown && cal.timeInMillis > startOfDay(now)) cal.add(Calendar.YEAR, -1)
        return cal.timeInMillis
    }

    fun startOfDay(time: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = time
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}

object TrashPolicy {
    fun isExpired(deletedAt: Long, now: Long, retentionDays: Int = Limits.TRASH_RETENTION_DAYS): Boolean {
        return now - deletedAt >= retentionDays * 86_400_000L
    }
}
