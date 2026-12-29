package app.superbook.notes.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Note timestamps are stored as epoch millis. Display them in the phone's
 * local timezone, never UTC.
 */
object NoteTimes {
    fun formatClock(
        millis: Long,
        zone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.CHINA,
    ): String = format(millis, "HH:mm", zone, locale)

    fun formatMonthDayClock(
        millis: Long,
        zone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.CHINA,
    ): String = format(millis, "M月d日 HH:mm", zone, locale)

    private fun format(
        millis: Long,
        pattern: String,
        zone: TimeZone,
        locale: Locale,
    ): String = SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(Date(millis))
}
