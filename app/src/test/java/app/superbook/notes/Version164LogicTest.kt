package app.superbook.notes

import app.superbook.notes.domain.CountdownDuplicate
import app.superbook.notes.domain.CountdownNameSearch
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.TagNotesSearch
import app.superbook.notes.domain.TagNotesSort
import app.superbook.notes.domain.TagNotesSortNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version164LogicTest {
    @Test
    fun tagNameSearchMatchesChineseAndIgnoresCase() {
        assertEquals("搜索标签名称", TagNameSearch.PLACEHOLDER)
        assertTrue(TagNameSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(TagNameSearch.EMPTY_BODY.contains("清除搜索"))
        assertEquals("清除搜索", TagNameSearch.CLEAR)
        assertTrue(TagNameSearch.matches("工作会议", "会议"))
        assertTrue(TagNameSearch.matches("Work", "work"))
        assertTrue(TagNameSearch.matches("日记", "  "))
        assertFalse(TagNameSearch.matches("日记", "购物"))
        val tags = listOf("工作会议", "日记", "Inbox")
        assertEquals(listOf("工作会议"), TagNameSearch.filter(tags, "会议") { it })
        assertEquals(listOf("Inbox"), TagNameSearch.filter(tags, "INBOX") { it })
        assertTrue(TagNameSearch.filter(tags, "没有这个标签") { it }.isEmpty())
    }

    @Test
    fun tagNotesSearchAndSortKeepDefaultUpdatedOrder() {
        assertEquals("搜索这个标签下的标题或正文", TagNotesSearch.PLACEHOLDER)
        assertTrue(TagNotesSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(TagNotesSearch.EMPTY_BODY.contains("清除搜索"))
        assertTrue(TagNotesSearch.EMPTY_BODY.contains("不会代替"))
        assertEquals("清除搜索", TagNotesSearch.CLEAR)
        assertTrue(TagNotesSearch.matches("购物清单", "买牛奶", "牛奶"))
        assertTrue(TagNotesSearch.matches("Work", "notes", "work"))
        assertTrue(TagNotesSearch.matches("日记", "今天很好", "日记"))
        assertFalse(TagNotesSearch.matches("日记", "今天很好", "购物"))
        assertTrue(TagNotesSearch.matches("日记", "今天很好", "  "))

        assertEquals(TagNotesSort.UPDATED, TagNotesSort.normalize(null))
        assertEquals(TagNotesSort.UPDATED, TagNotesSort.normalize("unknown"))
        assertEquals(TagNotesSort.CREATED, TagNotesSort.normalize(TagNotesSort.CREATED))
        assertEquals("更新时间", TagNotesSort.label(TagNotesSort.DEFAULT))
        assertEquals("创建时间", TagNotesSort.label(TagNotesSort.CREATED))
        assertEquals("标题", TagNotesSort.label(TagNotesSort.TITLE))

        val older = TagNotesSortNote("a", "Zebra", createdAt = 10, updatedAt = 40)
        val newerCreated = TagNotesSortNote("b", "Apple", createdAt = 30, updatedAt = 20)
        val middle = TagNotesSortNote("c", "Diary", createdAt = 20, updatedAt = 50)
        val notes = listOf(older, newerCreated, middle)
        assertEquals(listOf("c", "a", "b"), TagNotesSort.arrange(notes, TagNotesSort.DEFAULT).map { it.uuid })
        assertEquals(listOf("c", "a", "b"), TagNotesSort.arrange(notes, TagNotesSort.UPDATED).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), TagNotesSort.arrange(notes, TagNotesSort.CREATED).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), TagNotesSort.arrange(notes, TagNotesSort.TITLE).map { it.uuid })
    }

    @Test
    fun countdownDuplicateNamesCopyAndKeepsLockCopy() {
        assertEquals("复制", CountdownDuplicate.ACTION)
        assertEquals("生日 副本", CountdownDuplicate.copyTitle("生日"))
        assertEquals("未命名日子 副本", CountdownDuplicate.copyTitle("  "))
        assertTrue(CountdownDuplicate.copyTitle("Exam").endsWith("副本"))
        val copied = CountdownDuplicate.confirmation("生日 副本", reminderCopied = true, originalHadReminder = true)
        assertTrue(copied.contains("已复制"))
        assertTrue(copied.contains("原来的倒数日没有改动"))
        assertTrue(copied.contains("只留在这台手机"))
        assertTrue(copied.contains("当天提醒也已复制"))
        val skipped = CountdownDuplicate.confirmation("生日 副本", reminderCopied = false, originalHadReminder = true)
        assertTrue(skipped.contains("副本没有打开提醒"))
        val none = CountdownDuplicate.confirmation("生日 副本", reminderCopied = false, originalHadReminder = false)
        assertTrue(none.contains("副本也没有提醒"))
        assertEquals("已锁定", CountdownNameSearch.widgetTitle(appLocked = true, countdownName = "生日"))
        assertEquals("生日", CountdownNameSearch.widgetTitle(appLocked = false, countdownName = "生日"))
    }
}
