package app.superbook.notes.domain

import java.util.Calendar
import java.util.TimeZone

enum class CalendarTimeMode { CREATED, UPDATED }

data class CalendarNoteStamp(
    val uuid: String,
    val createdAt: Long,
    val updatedAt: Long,
    val visible: Boolean,
)

data class CalendarDayMark(
    val year: Int,
    val month: Int,
    val day: Int,
    val count: Int,
)

data class CalendarToday(
    val year: Int,
    val month: Int,
    val day: Int,
)

object CalendarNotes {
    const val TODAY = "今天"

    fun today(
        now: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault(),
    ): CalendarToday {
        val key = localDayKey(now, zone)
        return CalendarToday(key.first, key.second, key.third)
    }

    fun localDayKey(
        millis: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = millis }
        return Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    fun stampFor(note: CalendarNoteStamp, mode: CalendarTimeMode): Long =
        if (mode == CalendarTimeMode.CREATED) note.createdAt else note.updatedAt

    fun notesOnDay(
        notes: List<CalendarNoteStamp>,
        year: Int,
        month: Int,
        day: Int,
        mode: CalendarTimeMode,
        zone: TimeZone = TimeZone.getDefault(),
    ): List<CalendarNoteStamp> {
        return notes.filter { note ->
            if (!note.visible) return@filter false
            val key = localDayKey(stampFor(note, mode), zone)
            key.first == year && key.second == month && key.third == day
        }
    }

    fun monthMarks(
        notes: List<CalendarNoteStamp>,
        year: Int,
        month: Int,
        mode: CalendarTimeMode,
        zone: TimeZone = TimeZone.getDefault(),
    ): List<CalendarDayMark> {
        val counts = linkedMapOf<Int, Int>()
        notes.forEach { note ->
            if (!note.visible) return@forEach
            val key = localDayKey(stampFor(note, mode), zone)
            if (key.first == year && key.second == month) {
                counts[key.third] = (counts[key.third] ?: 0) + 1
            }
        }
        return counts.entries.sortedBy { it.key }.map { CalendarDayMark(year, month, it.key, it.value) }
    }

    fun localNoon(
        year: Int,
        month: Int,
        day: Int,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long {
        return Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }.timeInMillis
    }

    fun daysInMonth(year: Int, month: Int, zone: TimeZone = TimeZone.getDefault()): Int {
        return Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun weekdayOfFirst(
        year: Int,
        month: Int,
        zone: TimeZone = TimeZone.getDefault(),
        weekStart: String = CalendarWeekStart.MONDAY,
    ): Int {
        val cal = Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, 1)
        }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return if (CalendarWeekStart.normalize(weekStart) == CalendarWeekStart.SUNDAY) {
            dow - Calendar.SUNDAY
        } else {
            if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        }
    }
}
