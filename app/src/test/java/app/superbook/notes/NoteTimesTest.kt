package app.superbook.notes

import app.superbook.notes.domain.NoteTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class NoteTimesTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun shanghaiClockIsEightHoursAheadOfUtc() {
        val millis = Calendar.getInstance(shanghai).apply {
            set(2026, Calendar.DECEMBER, 29, 11, 59, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("11:59", NoteTimes.formatClock(millis, shanghai))
        assertEquals("03:59", NoteTimes.formatClock(millis, utc))
        assertNotEquals(
            NoteTimes.formatClock(millis, utc),
            NoteTimes.formatClock(millis, shanghai),
        )
    }

    @Test
    fun monthDayClockUsesTheGivenLocalZone() {
        val millis = Calendar.getInstance(shanghai).apply {
            set(2026, Calendar.DECEMBER, 29, 3, 59, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("12月29日 03:59", NoteTimes.formatMonthDayClock(millis, shanghai))
        assertEquals("12月28日 19:59", NoteTimes.formatMonthDayClock(millis, utc))
    }
}
