package app.superbook.notes

import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.ui.home.groupTimelineNotes
import app.superbook.notes.ui.home.timelineDateLabel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class TimelineGroupingTest {
    private val zone = TimeZone.getTimeZone("Asia/Shanghai")

    @Test
    fun dateLabelUsesChineseMonthDayAndWeekday() {
        val cal = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 29, 3, 59, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals("12月29日 · 星期二", timelineDateLabel(cal.timeInMillis, zone))
    }

    @Test
    fun pinnedNotesStayInOwnGroupAndOthersGroupByDay() {
        val day = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 29, 4, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val earlier = day - 24 * 60 * 60 * 1000L
        val notes = listOf(
            note("pin", day, pinnedAt = day),
            note("today", day, pinnedAt = null),
            note("yesterday", earlier, pinnedAt = null),
        )
        val sections = groupTimelineNotes(notes, zone)
        assertEquals(listOf("置顶", "12月29日 · 星期二", "12月28日 · 星期一"), sections.map { it.label })
        assertEquals(listOf("pin"), sections[0].notes.map { it.uuid })
        assertEquals(listOf("today"), sections[1].notes.map { it.uuid })
        assertEquals(listOf("yesterday"), sections[2].notes.map { it.uuid })
    }

    private fun note(id: String, updatedAt: Long, pinnedAt: Long?) = NoteEntity(
        uuid = id,
        title = id,
        bodyJson = "{}",
        notebookUuid = null,
        createdAt = updatedAt,
        updatedAt = updatedAt,
        pinnedAt = pinnedAt,
        deletedAt = null,
        paperId = "sand",
        charCount = 0,
        attachmentCount = 0,
        encrypted = false,
        revision = 1,
        deviceId = "test",
        dirty = false,
    )
}
