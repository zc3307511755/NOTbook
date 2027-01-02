package app.superbook.notes

import app.superbook.notes.domain.CalendarDayExport
import app.superbook.notes.domain.CalendarDayExportItem
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.UnfinishedTodoExport
import app.superbook.notes.domain.UnfinishedTodoExportItem
import app.superbook.notes.domain.UpcomingReminderExport
import app.superbook.notes.domain.UpcomingReminderExportItem
import app.superbook.notes.domain.UpcomingReminderItem
import app.superbook.notes.domain.UpcomingReminderKind
import app.superbook.notes.domain.UpcomingReminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Version174LogicTest {
    @Test
    fun unfinishedTodoExportWritesLocalMarkdownAndRefusesEmptyOrLockedApp() {
        assertEquals("导出未完成待办", UnfinishedTodoExport.ACTION)
        assertEquals("superbook-unfinished-todos.md", UnfinishedTodoExport.FILE_NAME)
        assertTrue(UnfinishedTodoExport.EMPTY.contains("没有写出文件"))
        assertTrue(UnfinishedTodoExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(UnfinishedTodoExport.LOCAL_ONLY.contains("不会上传笔记"))
        assertTrue(UnfinishedTodoExport.VISIBLE_ONLY.contains("锁定笔记本"))
        assertNull(UnfinishedTodoExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(UnfinishedTodoExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(UnfinishedTodoExport.LOCKED_APP, UnfinishedTodoExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(UnfinishedTodoExport.LOCKED_APP.contains("解锁"))
        assertFalse(UnfinishedTodoExport.LOCKED_APP.contains("买牛奶"))
        val markdown = UnfinishedTodoExport.markdown(
            listOf(
                UnfinishedTodoExportItem("周末采购", "生活", "买牛奶\n买面包", 2),
                UnfinishedTodoExportItem("复习", "学习", "看笔记", 1),
            ),
        )
        assertTrue(markdown.contains("## 周末采购"))
        assertTrue(markdown.contains("笔记本：生活"))
        assertTrue(markdown.contains("- [ ] 买牛奶"))
        assertTrue(markdown.contains("- [ ] 买面包"))
        assertTrue(markdown.contains("## 复习"))
        assertTrue(markdown.contains("看笔记"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(UnfinishedTodoExport.confirmBody(2).contains("2 条可见未完成待办"))
        assertTrue(UnfinishedTodoExport.resultMessage(2, 0).contains("已导出 2 条"))
        assertEquals(UnfinishedTodoExport.EMPTY, UnfinishedTodoExport.resultMessage(0, 0))
        assertTrue(SettingsSearch.search("导出未完成待办").any { it.id == "export-unfinished-todos" })
    }

    @Test
    fun upcomingReminderExportWritesVisibleTitlesAndHidesRealTitles() {
        assertEquals("导出即将到来的提醒", UpcomingReminderExport.ACTION)
        assertEquals("superbook-upcoming-reminders.md", UpcomingReminderExport.FILE_NAME)
        assertTrue(UpcomingReminderExport.EMPTY.contains("没有写出文件"))
        assertTrue(UpcomingReminderExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(UpcomingReminderExport.LOCAL_ONLY.contains("不会上传提醒"))
        assertTrue(UpcomingReminderExport.VISIBLE_ONLY.contains("通用名称"))
        assertTrue(UpcomingReminderExport.VISIBLE_ONLY.contains("每日写作提醒"))
        assertNull(UpcomingReminderExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(UpcomingReminderExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(UpcomingReminderExport.LOCKED_APP, UpcomingReminderExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(UpcomingReminderExport.LOCKED_APP.contains("解锁"))
        assertFalse(UpcomingReminderExport.LOCKED_APP.contains("工作会议"))
        val hidden = UpcomingReminderItem(
            id = "secret",
            kind = UpcomingReminderKind.NOTE,
            fireAt = 1_800_000_000_000L,
            title = UpcomingReminders.GENERIC_NOTE,
            titleHidden = true,
        )
        assertEquals(UpcomingReminders.GENERIC_NOTE, UpcomingReminderExport.visibleExportTitle(hidden))
        val hiddenCountdown = UpcomingReminderItem(
            id = "cd",
            kind = UpcomingReminderKind.COUNTDOWN,
            fireAt = 1_800_000_000_000L,
            title = "秘密考试",
            titleHidden = true,
        )
        assertEquals(UpcomingReminders.GENERIC_COUNTDOWN, UpcomingReminderExport.visibleExportTitle(hiddenCountdown))
        val listed = UpcomingReminderExport.itemsFrom(
            listOf(
                UpcomingReminderItem("open", UpcomingReminderKind.NOTE, 1_800_003_600_000L, "公开提醒", false),
                hidden,
                UpcomingReminderItem("daily", UpcomingReminderKind.DAILY, 1_800_001_800_000L, UpcomingReminders.DAILY_TITLE, false),
            ),
            TimeZone.getTimeZone("Asia/Shanghai"),
        )
        val markdown = UpcomingReminderExport.markdown(listed)
        assertTrue(markdown.contains("公开提醒"))
        assertTrue(markdown.contains(UpcomingReminders.GENERIC_NOTE))
        assertTrue(markdown.contains(UpcomingReminders.DAILY_TITLE))
        assertFalse(markdown.contains("秘密"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(UpcomingReminderExport.confirmBody(3).contains("3 条即将到来的提醒"))
        assertTrue(UpcomingReminderExport.resultMessage(3).contains("已导出 3 条"))
        assertEquals(UpcomingReminderExport.EMPTY, UpcomingReminderExport.resultMessage(0))
        assertTrue(SettingsSearch.search("导出即将到来的提醒").any { it.id == "export-upcoming-reminders" })
        val sample = UpcomingReminderExport.markdown(
            listOf(UpcomingReminderExportItem("1月2日 09:00", "公开提醒", false)),
        )
        assertTrue(sample.contains("时间：1月2日 09:00"))
    }

    @Test
    fun calendarDayExportWritesVisibleTitlesBodiesAndCurrentMode() {
        assertEquals("导出这一天", CalendarDayExport.ACTION)
        assertEquals("superbook-calendar-day.md", CalendarDayExport.FILE_NAME)
        assertTrue(CalendarDayExport.EMPTY.contains("没有写出文件"))
        assertTrue(CalendarDayExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(CalendarDayExport.LOCAL_ONLY.contains("不会上传笔记"))
        assertTrue(CalendarDayExport.VISIBLE_ONLY.contains("锁定笔记本"))
        assertEquals("创建时间", CalendarDayExport.modeLabel(CalendarTimeMode.CREATED))
        assertEquals("更新时间", CalendarDayExport.modeLabel(CalendarTimeMode.UPDATED))
        assertNull(CalendarDayExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(CalendarDayExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(CalendarDayExport.LOCKED_APP, CalendarDayExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(CalendarDayExport.LOCKED_APP.contains("解锁"))
        assertFalse(CalendarDayExport.LOCKED_APP.contains("工作会议"))
        val markdown = CalendarDayExport.markdown(
            listOf(
                CalendarDayExportItem("当天买菜", "牛奶和面包"),
                CalendarDayExportItem("当天会议", "下周一对齐"),
            ),
            2027,
            1,
            2,
            CalendarTimeMode.CREATED,
        )
        assertTrue(markdown.contains("2027年1月2日"))
        assertTrue(markdown.contains("日历方式：创建时间"))
        assertTrue(markdown.contains("## 当天买菜"))
        assertTrue(markdown.contains("牛奶和面包"))
        assertTrue(markdown.contains("## 当天会议"))
        assertTrue(markdown.contains("下周一对齐"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(CalendarDayExport.confirmBody(2, 2027, 1, 2, CalendarTimeMode.UPDATED, 1).contains("更新时间"))
        assertTrue(CalendarDayExport.confirmBody(2, 2027, 1, 2, CalendarTimeMode.UPDATED, 1).contains("尚未解锁"))
        assertTrue(CalendarDayExport.resultMessage(2, 0).contains("已导出 2 条"))
        assertEquals(CalendarDayExport.EMPTY, CalendarDayExport.resultMessage(0, 0))
        assertTrue(CalendarDayExport.resultMessage(0, 3).contains("尚未解锁"))
    }
}
