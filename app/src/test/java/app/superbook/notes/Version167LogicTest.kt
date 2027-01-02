package app.superbook.notes

import app.superbook.notes.domain.CalendarMonthJump
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarToday
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.CountdownListSort
import app.superbook.notes.domain.CountdownListSortItem
import app.superbook.notes.domain.CountdownNameSearch
import app.superbook.notes.domain.UnfinishedTodoItem
import app.superbook.notes.domain.UnfinishedTodoSearch
import app.superbook.notes.domain.UnfinishedTodoSort
import app.superbook.notes.domain.UnfinishedTodos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Version167LogicTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

    @Test
    fun countdownSortKeepsPinnedFirstAndWorksWithNameSearch() {
        assertEquals(CountdownListSort.DATE, CountdownListSort.normalize(null))
        assertEquals(CountdownListSort.DATE, CountdownListSort.normalize("unknown"))
        assertEquals(CountdownListSort.NAME, CountdownListSort.normalize(CountdownListSort.NAME))
        assertEquals("日期", CountdownListSort.label(CountdownListSort.DEFAULT))
        assertEquals("名称", CountdownListSort.label(CountdownListSort.NAME))

        val pinnedLater = CountdownListSortItem("p-late", "Zebra 生日", eventAt = 300, pinned = true)
        val pinnedSoon = CountdownListSortItem("p-soon", "apple 考试", eventAt = 100, pinned = true)
        val banana = CountdownListSortItem("banana", "Banana 旅行", eventAt = 50, pinned = false)
        val diary = CountdownListSortItem("diary", "日记", eventAt = 200, pinned = false)
        val items = listOf(pinnedLater, banana, diary, pinnedSoon)

        assertEquals(
            listOf("p-soon", "p-late", "banana", "diary"),
            CountdownListSort.arrange(items, CountdownListSort.DATE).map { it.uuid },
        )
        assertEquals(
            listOf("p-soon", "p-late", "banana", "diary"),
            CountdownListSort.arrange(items, CountdownListSort.NAME).map { it.uuid },
        )

        val searched = CountdownNameSearch.filter(items, "考试") { it.title } +
            CountdownNameSearch.filter(items, "Banana") { it.title }
        assertEquals(
            listOf("p-soon", "banana"),
            CountdownListSort.arrange(searched, CountdownListSort.NAME).map { it.uuid },
        )
        assertEquals(
            listOf("p-soon", "banana"),
            CountdownListSort.arrange(searched, CountdownListSort.DATE).map { it.uuid },
        )
        assertEquals("已锁定", CountdownNameSearch.widgetTitle(appLocked = true, countdownName = "秘密生日"))
        assertFalse(CountdownNameSearch.widgetTitle(true, "秘密生日").contains("秘密生日"))
    }

    @Test
    fun unfinishedTodoSortKeepsUpdatedDefaultAndHidesLockedNotes() {
        assertEquals(UnfinishedTodoSort.UPDATED, UnfinishedTodoSort.normalize(null))
        assertEquals(UnfinishedTodoSort.UPDATED, UnfinishedTodoSort.normalize("unknown"))
        assertEquals(UnfinishedTodoSort.TITLE, UnfinishedTodoSort.normalize(UnfinishedTodoSort.TITLE))
        assertEquals(UnfinishedTodoSort.UNCHECKED, UnfinishedTodoSort.normalize(UnfinishedTodoSort.UNCHECKED))
        assertEquals("更新时间", UnfinishedTodoSort.label(UnfinishedTodoSort.DEFAULT))
        assertEquals("标题", UnfinishedTodoSort.label(UnfinishedTodoSort.TITLE))
        assertEquals("未完成数量", UnfinishedTodoSort.label(UnfinishedTodoSort.UNCHECKED))
        assertTrue(UnfinishedTodos.SKIPPED_LOCKED.contains("锁定笔记本"))
        assertTrue(UnfinishedTodos.SKIPPED_LOCKED.contains("不会显示"))

        val older = UnfinishedTodoItem("old", "Zebra 购物", "生活", 1, locked = false, todoText = "买牛奶", updatedAt = 10)
        val newer = UnfinishedTodoItem("new", "apple 日记", "生活", 3, locked = false, todoText = "写完", updatedAt = 30)
        val middle = UnfinishedTodoItem("mid", "Banana 工作", "工作", 3, locked = false, todoText = "开会", updatedAt = 20)
        val locked = UnfinishedTodoItem("secret", "秘密标题", "私密本", 9, locked = true, todoText = "秘密待办", updatedAt = 40)
        val items = listOf(older, newer, middle, locked)

        assertEquals(
            listOf("new", "mid", "old"),
            UnfinishedTodoSort.arrange(items, UnfinishedTodoSort.UPDATED).map { it.uuid },
        )
        assertEquals(
            listOf("new", "mid", "old"),
            UnfinishedTodoSort.arrange(items, UnfinishedTodoSort.TITLE).map { it.uuid },
        )
        assertEquals(
            listOf("new", "mid", "old"),
            UnfinishedTodoSort.arrange(items, UnfinishedTodoSort.UNCHECKED).map { it.uuid },
        )
        assertTrue(UnfinishedTodoSort.arrange(items, UnfinishedTodoSort.TITLE).none { it.uuid == "secret" })
        assertTrue(UnfinishedTodoSort.arrange(items, UnfinishedTodoSort.UNCHECKED).none { it.unchecked == 9 })

        val searched = UnfinishedTodoSearch.filter(items, "生活")
        assertEquals(
            listOf("new", "old"),
            UnfinishedTodoSort.arrange(searched, UnfinishedTodoSort.UPDATED).map { it.uuid },
        )
        assertEquals(
            listOf("new", "old"),
            UnfinishedTodoSort.arrange(searched, UnfinishedTodoSort.TITLE).map { it.uuid },
        )
        assertEquals(
            listOf("new", "old"),
            UnfinishedTodoSort.arrange(searched, UnfinishedTodoSort.UNCHECKED).map { it.uuid },
        )
        assertTrue(UnfinishedTodoSearch.filter(items, "秘密").isEmpty())
    }

    @Test
    fun calendarMonthJumpSelectsFirstOrTodayAndRejectsInvalidInput() {
        assertEquals("跳到某月", CalendarMonthJump.ACTION)
        assertTrue(CalendarMonthJump.INVALID.contains("没有改动"))
        val today = CalendarToday(2027, 1, 2)

        val other = CalendarMonthJump.apply("2026", "8", today)
        assertEquals(2026, other!!.year)
        assertEquals(8, other.month)
        assertEquals(1, other.selectedDay)

        val current = CalendarMonthJump.apply("2027", "1", today)
        assertEquals(2027, current!!.year)
        assertEquals(1, current.month)
        assertEquals(2, current.selectedDay)

        assertNull(CalendarMonthJump.apply("2027", "1", today, cancelled = true))
        assertNull(CalendarMonthJump.apply("", "3", today))
        assertNull(CalendarMonthJump.apply("abc", "3", today))
        assertNull(CalendarMonthJump.apply("2027", "0", today))
        assertNull(CalendarMonthJump.apply("2027", "13", today))
        assertNull(CalendarMonthJump.apply("0", "3", today))
        assertNull(CalendarMonthJump.parseYear("  "))
        assertEquals(12, CalendarMonthJump.parseMonth("12"))

        // After jumping to August 2027, week start still decides the lead.
        assertEquals(6, CalendarNotes.weekdayOfFirst(2027, 8, shanghai, CalendarWeekStart.MONDAY))
        assertEquals(0, CalendarNotes.weekdayOfFirst(2027, 8, shanghai, CalendarWeekStart.SUNDAY))
        assertEquals(31, CalendarNotes.daysInMonth(2027, 8, shanghai))
    }
}
