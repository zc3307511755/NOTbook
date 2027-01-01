package app.superbook.notes

import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.CalendarNoteStamp
import app.superbook.notes.domain.UnfinishedTodoItem
import app.superbook.notes.domain.UnfinishedTodoSearch
import app.superbook.notes.domain.UnfinishedTodos
import app.superbook.notes.domain.UpcomingReminderItem
import app.superbook.notes.domain.UpcomingReminderKind
import app.superbook.notes.domain.UpcomingReminderSearch
import app.superbook.notes.domain.UpcomingReminders
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Version163LogicTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

    @Test
    fun unfinishedTodoSearchMatchesVisibleTextAndHidesLockedNotes() {
        assertEquals("搜索标题、笔记本或未完成待办", UnfinishedTodoSearch.PLACEHOLDER)
        assertTrue(UnfinishedTodoSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(UnfinishedTodoSearch.EMPTY_BODY.contains("清除搜索"))
        assertTrue(UnfinishedTodoSearch.EMPTY_BODY.contains("不会代替"))
        assertEquals("清除搜索", UnfinishedTodoSearch.CLEAR)

        val document = NoteDocument(
            listOf(
                NoteBlock.Todo(text = "买牛奶", checked = false),
                NoteBlock.Todo(text = "已完成事项", checked = true),
            ),
        )
        assertEquals("买牛奶", UnfinishedTodoSearch.unfinishedText(document))
        assertTrue(UnfinishedTodoSearch.matches("购物清单", "生活", "买牛奶", "牛奶"))
        assertTrue(UnfinishedTodoSearch.matches("Work", "Inbox", "buy milk", "work"))
        assertTrue(UnfinishedTodoSearch.matches("日记", "日记本", "写完", "日记本"))
        assertFalse(UnfinishedTodoSearch.matches("日记", "生活", "买牛奶", "考试"))
        assertTrue(UnfinishedTodoSearch.matches("日记", "生活", "买牛奶", "  "))
        assertFalse(UnfinishedTodoSearch.unfinishedText(document).contains("已完成事项"))

        val live = UnfinishedTodoItem("live", "购物清单", "生活", 1, locked = false, todoText = "买牛奶")
        val locked = UnfinishedTodoItem("locked", "秘密标题", "私密本", 1, locked = true, todoText = "秘密待办")
        val filtered = UnfinishedTodoSearch.filter(listOf(live, locked), "秘密")
        assertTrue(filtered.isEmpty())
        assertEquals(listOf("live"), UnfinishedTodoSearch.filter(listOf(live, locked), "牛奶").map { it.uuid })
        assertEquals(listOf("live"), UnfinishedTodoSearch.filter(listOf(live, locked), "生活").map { it.uuid })
        assertTrue(UnfinishedTodos.shouldList(null, null, locked = true, unchecked = 1).not())
        assertFalse(UnfinishedTodos.isLive(1L, null))
        assertFalse(UnfinishedTodos.isLive(null, 2L))
    }

    @Test
    fun upcomingReminderSearchUsesVisibleTitlesAndTimeText() {
        assertEquals("搜索提醒标题或时间", UpcomingReminderSearch.PLACEHOLDER)
        assertTrue(UpcomingReminderSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(UpcomingReminderSearch.EMPTY_BODY.contains("清除搜索"))
        assertEquals("清除搜索", UpcomingReminderSearch.CLEAR)
        assertTrue(UpcomingReminders.DELIVERY_NOTICE.contains("不等于保证送达"))

        val fireAt = CalendarNotes.localNoon(2027, 1, 2, shanghai) + 8 * 60 * 60 * 1000
        val time = UpcomingReminderSearch.timeText(fireAt, shanghai)
        assertTrue(time.contains("1月2日"))

        val open = UpcomingReminderItem(
            id = "open",
            kind = UpcomingReminderKind.NOTE,
            fireAt = fireAt,
            title = "公开提醒笔记",
            titleHidden = false,
            noteUuid = "n1",
            canOpen = true,
        )
        val hidden = UpcomingReminderItem(
            id = "hidden",
            kind = UpcomingReminderKind.NOTE,
            fireAt = fireAt,
            title = UpcomingReminders.GENERIC_NOTE,
            titleHidden = true,
            noteUuid = "n2",
            canOpen = false,
        )
        val countdown = UpcomingReminderItem(
            id = "cd",
            kind = UpcomingReminderKind.COUNTDOWN,
            fireAt = fireAt,
            title = UpcomingReminders.GENERIC_COUNTDOWN,
            titleHidden = true,
            countdownUuid = "c1",
            canOpen = true,
        )
        assertTrue(UpcomingReminderSearch.matches(open, "公开", time))
        assertTrue(UpcomingReminderSearch.matches(open, "1月2日", time))
        assertFalse(UpcomingReminderSearch.matches(hidden, "秘密标题", time))
        assertFalse(UpcomingReminderSearch.matches(hidden, "秘密正文", time))
        assertTrue(UpcomingReminderSearch.matches(hidden, "笔记提醒", time))
        assertFalse(UpcomingReminderSearch.matches(countdown, "生日", time))
        assertTrue(UpcomingReminderSearch.matches(countdown, "倒数日提醒", time))
        assertTrue(UpcomingReminderSearch.matches(open, "  ", time))
        assertEquals(
            listOf("open"),
            UpcomingReminderSearch.filter(listOf(open, hidden, countdown), "公开", shanghai).map { it.id },
        )
        assertEquals(
            listOf("hidden"),
            UpcomingReminderSearch.filter(listOf(open, hidden, countdown), "笔记提醒", shanghai).map { it.id },
        )
    }

    @Test
    fun calendarTodayJumpSelectsCurrentMonthAndDay() {
        assertEquals("今天", CalendarNotes.TODAY)
        val now = CalendarNotes.localNoon(2027, 1, 2, shanghai)
        val today = CalendarNotes.today(now, shanghai)
        assertEquals(2027, today.year)
        assertEquals(1, today.month)
        assertEquals(2, today.day)

        val stamps = listOf(
            CalendarNoteStamp("visible", now, now, visible = true),
            CalendarNoteStamp("locked", now, now, visible = false),
        )
        val onToday = CalendarNotes.notesOnDay(stamps, today.year, today.month, today.day, CalendarTimeMode.UPDATED, shanghai)
        assertEquals(listOf("visible"), onToday.map { it.uuid })
        assertTrue(onToday.none { it.uuid == "locked" })
    }
}
