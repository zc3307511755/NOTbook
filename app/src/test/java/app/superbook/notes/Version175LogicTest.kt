package app.superbook.notes

import app.superbook.notes.domain.CalendarMonthExport
import app.superbook.notes.domain.CalendarMonthExportItem
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.SearchResultsExport
import app.superbook.notes.domain.SearchResultsExportItem
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TemplateListSort
import app.superbook.notes.domain.TemplateListSortItem
import app.superbook.notes.domain.TemplatePin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version175LogicTest {
    @Test
    fun pinnedTemplatesStayAboveUnpinnedInDefaultAndNameSorts() {
        assertEquals("置顶", TemplatePin.PIN)
        assertEquals("取消置顶", TemplatePin.UNPIN)
        assertEquals("取消置顶", TemplatePin.actionLabel(true))
        assertEquals("置顶", TemplatePin.actionLabel(false))
        assertNull(TemplatePin.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertEquals(TemplatePin.LOCKED_APP, TemplatePin.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertFalse(TemplatePin.LOCKED_APP.contains("日记"))
        assertTrue(SettingsSearch.search("置顶").any { it.id == "templates" })

        val diary = TemplateListSortItem("tpl-diary", "日记", builtIn = true, savedIndex = 0, pinned = false)
        val week = TemplateListSortItem("tpl-week", "周计划", builtIn = true, savedIndex = 1, pinned = true)
        val zebra = TemplateListSortItem("tpl-zebra", "Zebra 草稿", builtIn = false, savedIndex = 2, pinned = true)
        val apple = TemplateListSortItem("tpl-apple", "apple 清单", builtIn = false, savedIndex = 3, pinned = false)
        val items = listOf(diary, week, zebra, apple)

        assertEquals(
            listOf("tpl-week", "tpl-zebra", "tpl-diary", "tpl-apple"),
            TemplateListSort.arrange(items, TemplateListSort.SAVED).map { it.uuid },
        )
        assertEquals(
            listOf("tpl-zebra", "tpl-week", "tpl-apple", "tpl-diary"),
            TemplateListSort.arrange(items, TemplateListSort.NAME).map { it.uuid },
        )
        val unpinnedOnly = items.map { it.copy(pinned = false) }
        assertEquals(
            listOf("tpl-diary", "tpl-week", "tpl-zebra", "tpl-apple"),
            TemplateListSort.arrange(unpinnedOnly, TemplateListSort.SAVED).map { it.uuid },
        )
    }

    @Test
    fun searchResultsExportWritesVisibleNotesAndMentionsFilteredOnly() {
        assertEquals("导出搜索结果", SearchResultsExport.ACTION)
        assertEquals("superbook-search-results.md", SearchResultsExport.FILE_NAME)
        assertTrue(SearchResultsExport.EMPTY.contains("没有写出文件"))
        assertTrue(SearchResultsExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(SearchResultsExport.LOCAL_ONLY.contains("不会上传笔记"))
        assertTrue(SearchResultsExport.VISIBLE_ONLY.contains("锁定笔记本"))
        assertTrue(SearchResultsExport.FILTERED_ONLY.contains("筛选"))
        assertNull(SearchResultsExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(SearchResultsExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(SearchResultsExport.LOCKED_APP, SearchResultsExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(SearchResultsExport.LOCKED_APP.contains("解锁"))
        assertFalse(SearchResultsExport.LOCKED_APP.contains("工作会议"))
        val markdown = SearchResultsExport.markdown(
            listOf(
                SearchResultsExportItem("周末采购", "牛奶和面包"),
                SearchResultsExportItem("复习", "看笔记"),
            ),
            "牛奶",
            filteredOnly = false,
        )
        assertTrue(markdown.contains("搜索词：牛奶"))
        assertTrue(markdown.contains("## 周末采购"))
        assertTrue(markdown.contains("牛奶和面包"))
        assertTrue(markdown.contains("## 复习"))
        assertTrue(markdown.contains("不是加密备份"))
        val filteredMarkdown = SearchResultsExport.markdown(
            listOf(SearchResultsExportItem("筛选笔记", "筛选正文")),
            "",
            filteredOnly = true,
        )
        assertTrue(filteredMarkdown.contains("筛选"))
        assertTrue(SearchResultsExport.confirmBody(2, "牛奶", filteredOnly = false).contains("2 条可见结果"))
        assertTrue(SearchResultsExport.confirmBody(3, "", filteredOnly = true).contains("筛选"))
        assertTrue(SearchResultsExport.resultMessage(2, 0, filteredOnly = false).contains("已导出 2 条"))
        assertTrue(SearchResultsExport.resultMessage(3, 0, filteredOnly = true).contains("筛选结果"))
        assertEquals(SearchResultsExport.EMPTY, SearchResultsExport.resultMessage(0, 0, filteredOnly = false))
    }

    @Test
    fun calendarMonthExportGroupsVisibleNotesByDayAndCurrentMode() {
        assertEquals("导出这个月", CalendarMonthExport.ACTION)
        assertEquals("superbook-calendar-month.md", CalendarMonthExport.FILE_NAME)
        assertTrue(CalendarMonthExport.EMPTY.contains("没有写出文件"))
        assertTrue(CalendarMonthExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(CalendarMonthExport.LOCAL_ONLY.contains("不会上传笔记"))
        assertTrue(CalendarMonthExport.VISIBLE_ONLY.contains("锁定笔记本"))
        assertTrue(CalendarMonthExport.VISIBLE_ONLY.contains("按日期分组"))
        assertEquals("创建时间", CalendarMonthExport.modeLabel(CalendarTimeMode.CREATED))
        assertEquals("更新时间", CalendarMonthExport.modeLabel(CalendarTimeMode.UPDATED))
        assertNull(CalendarMonthExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(CalendarMonthExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(CalendarMonthExport.LOCKED_APP, CalendarMonthExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(CalendarMonthExport.LOCKED_APP.contains("解锁"))
        assertFalse(CalendarMonthExport.LOCKED_APP.contains("工作会议"))
        val markdown = CalendarMonthExport.markdown(
            listOf(
                CalendarMonthExportItem(2, "当天买菜", "牛奶和面包"),
                CalendarMonthExportItem(2, "当天会议", "下周一对齐"),
                CalendarMonthExportItem(5, "五日笔记", "五日正文"),
            ),
            2027,
            1,
            CalendarTimeMode.CREATED,
        )
        assertTrue(markdown.contains("2027年1月"))
        assertTrue(markdown.contains("日历方式：创建时间"))
        assertTrue(markdown.contains("## 1月2日"))
        assertTrue(markdown.contains("### 当天买菜"))
        assertTrue(markdown.contains("牛奶和面包"))
        assertTrue(markdown.contains("### 当天会议"))
        assertTrue(markdown.contains("## 1月5日"))
        assertTrue(markdown.contains("五日正文"))
        assertTrue(markdown.indexOf("## 1月2日") < markdown.indexOf("## 1月5日"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(CalendarMonthExport.confirmBody(3, 2027, 1, CalendarTimeMode.UPDATED, 1).contains("更新时间"))
        assertTrue(CalendarMonthExport.confirmBody(3, 2027, 1, CalendarTimeMode.UPDATED, 1).contains("按日期分组"))
        assertTrue(CalendarMonthExport.confirmBody(3, 2027, 1, CalendarTimeMode.UPDATED, 1).contains("尚未解锁"))
        assertTrue(CalendarMonthExport.resultMessage(3, 0).contains("已导出 3 条"))
        assertEquals(CalendarMonthExport.EMPTY, CalendarMonthExport.resultMessage(0, 0))
        assertTrue(CalendarMonthExport.resultMessage(0, 2).contains("尚未解锁"))
    }
}
