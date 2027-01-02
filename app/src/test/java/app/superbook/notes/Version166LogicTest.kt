package app.superbook.notes

import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.CountdownExport
import app.superbook.notes.domain.CountdownExportItem
import app.superbook.notes.domain.CountdownImport
import app.superbook.notes.domain.NotebookListSort
import app.superbook.notes.domain.NotebookListSortItem
import app.superbook.notes.domain.SettingsSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class Version166LogicTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

    @Test
    fun countdownImportReadsExportMarkdownAndSkipsBadLines() {
        assertEquals("导入倒数日", CountdownImport.ACTION)
        assertTrue(CountdownImport.EMPTY.contains("没有可读的倒数日"))
        assertTrue(CountdownImport.EMPTY.contains("没有改动"))
        assertTrue(CountdownImport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(CountdownImport.NEVER_OVERWRITE.contains("不会覆盖"))
        assertTrue(CountdownImport.skippedMessage(2).contains("跳过了 2"))
        assertTrue(SettingsSearch.search("导入倒数日").any { it.id == "import-countdown" })
        assertNull(CountdownImport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(CountdownImport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(CountdownImport.LOCKED_APP, CountdownImport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))

        val calendar = Calendar.getInstance(shanghai).apply {
            set(2027, Calendar.MARCH, 1, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val markdown = CountdownExport.markdown(
            listOf(
                CountdownExportItem("生日", calendar.timeInMillis, repeatYearly = true, pinned = true),
                CountdownExportItem("考试", calendar.timeInMillis, repeatYearly = false, pinned = false),
            ),
            Locale.CHINA,
        )
        val parsed = CountdownImport.parse(markdown, TimeZone.getDefault(), Locale.CHINA)
        assertEquals(2, parsed.items.size)
        assertEquals(0, parsed.skipped)
        assertEquals("生日", parsed.items[0].title)
        assertTrue(parsed.items[0].repeatYearly)
        assertTrue(parsed.items[0].pinned)
        assertEquals("考试", parsed.items[1].title)
        assertFalse(parsed.items[1].repeatYearly)
        assertFalse(parsed.items[1].pinned)
        val importedDay = Calendar.getInstance().apply { timeInMillis = parsed.items[0].eventAt }
        assertEquals(2027, importedDay.get(Calendar.YEAR))
        assertEquals(Calendar.MARCH, importedDay.get(Calendar.MONTH))
        assertEquals(1, importedDay.get(Calendar.DAY_OF_MONTH))

        val mixed = """
            # Superbook 倒数日
            - 名称：纪念日
              日期：2027-04-02
              每年重复：是
              置顶：否
            这一行读不出来
            - 名称：缺日期
              每年重复：否
            旅行,2027/5/3,否,是
        """.trimIndent()
        val mixedParsed = CountdownImport.parse(mixed, shanghai, Locale.CHINA)
        assertEquals(listOf("纪念日", "旅行"), mixedParsed.items.map { it.title })
        assertTrue(mixedParsed.items[0].repeatYearly)
        assertTrue(mixedParsed.items[1].pinned)
        assertEquals(2, mixedParsed.skipped)
        assertTrue(CountdownImport.parse("还没有可读内容", shanghai).items.isEmpty())
        assertTrue(CountdownImport.resultMessage(2, 1).contains("已导入 2"))
        assertEquals(CountdownImport.EMPTY, CountdownImport.resultMessage(0, 3))
    }

    @Test
    fun calendarWeekStartKeepsMondayDefaultAndMovesSundayLead() {
        assertEquals(CalendarWeekStart.MONDAY, CalendarWeekStart.normalize(null))
        assertEquals(CalendarWeekStart.MONDAY, CalendarWeekStart.normalize("unknown"))
        assertEquals(CalendarWeekStart.SUNDAY, CalendarWeekStart.normalize(CalendarWeekStart.SUNDAY))
        assertEquals("周一", CalendarWeekStart.label(CalendarWeekStart.DEFAULT))
        assertEquals("周日", CalendarWeekStart.label(CalendarWeekStart.SUNDAY))
        assertEquals(listOf("一", "二", "三", "四", "五", "六", "日"), CalendarWeekStart.headerLabels(CalendarWeekStart.MONDAY))
        assertEquals(listOf("日", "一", "二", "三", "四", "五", "六"), CalendarWeekStart.headerLabels(CalendarWeekStart.SUNDAY))
        assertTrue(SettingsSearch.search("一周从哪天开始").any { it.id == "calendar-week-start" })
        assertTrue(SettingsSearch.search("周日").any { it.id == "calendar-week-start" })

        // 2027-01-01 is Friday.
        assertEquals(4, CalendarNotes.weekdayOfFirst(2027, 1, shanghai))
        assertEquals(4, CalendarNotes.weekdayOfFirst(2027, 1, shanghai, CalendarWeekStart.MONDAY))
        assertEquals(5, CalendarNotes.weekdayOfFirst(2027, 1, shanghai, CalendarWeekStart.SUNDAY))
        // 2027-08-01 is Sunday.
        assertEquals(6, CalendarNotes.weekdayOfFirst(2027, 8, shanghai, CalendarWeekStart.MONDAY))
        assertEquals(0, CalendarNotes.weekdayOfFirst(2027, 8, shanghai, CalendarWeekStart.SUNDAY))
    }

    @Test
    fun notebookListSortKeepsManualDefaultAndHidesLockedCounts() {
        assertEquals(NotebookListSort.MANUAL, NotebookListSort.normalize(null))
        assertEquals(NotebookListSort.MANUAL, NotebookListSort.normalize("unknown"))
        assertEquals(NotebookListSort.NAME, NotebookListSort.normalize(NotebookListSort.NAME))
        assertEquals(NotebookListSort.COUNT, NotebookListSort.normalize(NotebookListSort.COUNT))
        assertEquals("手动顺序", NotebookListSort.label(NotebookListSort.DEFAULT))
        assertEquals("名称", NotebookListSort.label(NotebookListSort.NAME))
        assertEquals("笔记数量", NotebookListSort.label(NotebookListSort.COUNT))
        assertTrue(NotebookListSort.showsManualMove(NotebookListSort.MANUAL))
        assertFalse(NotebookListSort.showsManualMove(NotebookListSort.NAME))
        assertTrue(NotebookListSort.MANUAL_ONLY_MOVE.contains("手动顺序"))

        val pinnedZebra = NotebookListSortItem("p-z", "Zebra", pinned = true, liveCount = 1, manualIndex = 0)
        val pinnedApple = NotebookListSortItem("p-a", "Apple", pinned = true, liveCount = 4, manualIndex = 1)
        val work = NotebookListSortItem("work", "工作", pinned = false, liveCount = 2, manualIndex = 2)
        val diary = NotebookListSortItem("diary", "日记", pinned = false, liveCount = 8, manualIndex = 3)
        val locked = NotebookListSortItem("secret", "私密", pinned = false, liveCount = null, manualIndex = 4)
        val items = listOf(pinnedZebra, pinnedApple, work, diary, locked)

        assertEquals(
            listOf("p-z", "p-a", "work", "diary", "secret"),
            NotebookListSort.arrange(items, NotebookListSort.MANUAL).map { it.uuid },
        )
        assertEquals(
            listOf("p-a", "p-z", "work", "diary", "secret"),
            NotebookListSort.arrange(items, NotebookListSort.NAME).map { it.uuid },
        )
        assertEquals(
            listOf("p-a", "p-z", "diary", "work", "secret"),
            NotebookListSort.arrange(items, NotebookListSort.COUNT).map { it.uuid },
        )
        val lockedPinned = NotebookListSortItem("p-lock", "锁本", pinned = true, liveCount = null, manualIndex = 0)
        val pinnedOpen = NotebookListSortItem("p-open", "开本", pinned = true, liveCount = 9, manualIndex = 1)
        assertEquals(
            listOf("p-open", "p-lock"),
            NotebookListSort.arrange(listOf(lockedPinned, pinnedOpen), NotebookListSort.COUNT).map { it.uuid },
        )
    }
}
