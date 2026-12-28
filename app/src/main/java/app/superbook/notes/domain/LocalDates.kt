package app.superbook.notes.domain

import java.util.Calendar
import java.util.TimeZone

/**
 * Material3 DatePicker stores the selected day as UTC midnight.
 * Local timestamps must be converted both ways, otherwise UTC+8 users
 * see and save the previous calendar day.
 */
object LocalDates {
    fun utcMidnightForLocalDate(
        localMillis: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val local = Calendar.getInstance(zone).apply { timeInMillis = localMillis }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }.timeInMillis
    }

    fun localMillisKeepingTime(
        utcDateMillis: Long,
        localMillis: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDateMillis }
        return Calendar.getInstance(zone).apply {
            timeInMillis = localMillis
            set(Calendar.YEAR, utc.get(Calendar.YEAR))
            set(Calendar.MONTH, utc.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun localStartOfDayFromUtcDate(
        utcDateMillis: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDateMillis }
        return Calendar.getInstance(zone).apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }.timeInMillis
    }
}
