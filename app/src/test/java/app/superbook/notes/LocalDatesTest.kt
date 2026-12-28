package app.superbook.notes

import app.superbook.notes.domain.LocalDates
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class LocalDatesTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

    @Test
    fun shanghaiMidnightMapsToSameUtcCalendarDay() {
        val localMidnight = Calendar.getInstance(shanghai).apply {
            set(2026, Calendar.DECEMBER, 29, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val utc = LocalDates.utcMidnightForLocalDate(localMidnight, shanghai)
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        assertEquals(2026, utcCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, utcCal.get(Calendar.MONTH))
        assertEquals(29, utcCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, utcCal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun pickerRoundTripKeepsShanghaiDate() {
        val localMidnight = Calendar.getInstance(shanghai).apply {
            set(2026, Calendar.DECEMBER, 29, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val picked = LocalDates.utcMidnightForLocalDate(localMidnight, shanghai)
        val restored = LocalDates.localStartOfDayFromUtcDate(picked, shanghai)
        assertEquals(localMidnight, restored)
        val evening = localMidnight + 20 * 60 * 60 * 1000L
        val kept = LocalDates.localMillisKeepingTime(picked, evening, shanghai)
        val cal = Calendar.getInstance(shanghai).apply { timeInMillis = kept }
        assertEquals(29, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, cal.get(Calendar.HOUR_OF_DAY))
    }
}
