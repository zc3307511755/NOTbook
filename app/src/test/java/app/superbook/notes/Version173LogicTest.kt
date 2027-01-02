package app.superbook.notes

import app.superbook.notes.domain.ArchiveExport
import app.superbook.notes.domain.ArchiveExportItem
import app.superbook.notes.domain.BatchRemoveRecent
import app.superbook.notes.domain.BatchRemoveRecentResult
import app.superbook.notes.domain.RecentOpenEntry
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.TagNotesExport
import app.superbook.notes.domain.TagNotesExportItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version173LogicTest {
    @Test
    fun archiveExportWritesLocalMarkdownAndRefusesEmptyOrLockedApp() {
        assertEquals("导出已归档", ArchiveExport.ACTION)
        assertEquals("superbook-archived.md", ArchiveExport.FILE_NAME)
        assertTrue(ArchiveExport.EMPTY.contains("没有写出文件"))
        assertTrue(ArchiveExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(ArchiveExport.LOCAL_ONLY.contains("不会上传笔记"))
        assertTrue(ArchiveExport.VISIBLE_ONLY.contains("锁定笔记本"))
        assertNull(ArchiveExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(ArchiveExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(ArchiveExport.LOCKED_APP, ArchiveExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(ArchiveExport.LOCKED_APP.contains("解锁"))
        assertFalse(ArchiveExport.LOCKED_APP.contains("工作会议"))
        val markdown = ArchiveExport.markdown(
            listOf(
                ArchiveExportItem("归档买菜", "牛奶和面包"),
                ArchiveExportItem("归档会议", "下周一对齐"),
            ),
        )
        assertTrue(markdown.contains("## 归档买菜"))
        assertTrue(markdown.contains("牛奶和面包"))
        assertTrue(markdown.contains("## 归档会议"))
        assertTrue(markdown.contains("下周一对齐"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(ArchiveExport.confirmBody(2, 1).contains("2 条可见已归档"))
        assertTrue(ArchiveExport.confirmBody(2, 1).contains("尚未解锁"))
        assertTrue(ArchiveExport.resultMessage(2, 0).contains("已导出 2 条"))
        assertEquals(ArchiveExport.EMPTY, ArchiveExport.resultMessage(0, 0))
        assertTrue(ArchiveExport.resultMessage(0, 3).contains("尚未解锁"))
        assertTrue(SettingsSearch.search("导出已归档").any { it.id == "export-archived" })
    }

    @Test
    fun tagNotesExportWritesLocalMarkdownAndHidesTagNameOnLock() {
        assertEquals("导出该标签笔记", TagNotesExport.ACTION)
        assertEquals("superbook-tag-notes.md", TagNotesExport.FILE_NAME)
        assertTrue(TagNotesExport.EMPTY.contains("没有写出文件"))
        assertTrue(TagNotesExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(TagNotesExport.LOCAL_ONLY.contains("不会上传笔记"))
        assertTrue(TagNotesExport.VISIBLE_ONLY.contains("锁定笔记本"))
        assertNull(TagNotesExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(TagNotesExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(TagNotesExport.LOCKED_APP, TagNotesExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(TagNotesExport.LOCKED_APP.contains("解锁"))
        assertFalse(TagNotesExport.LOCKED_APP.contains("工作会议"))
        assertFalse(TagNotesExport.LOCKED_APP.contains("秘密标签"))
        val markdown = TagNotesExport.markdown(
            listOf(
                TagNotesExportItem("标签买菜", "牛奶和面包"),
                TagNotesExportItem("标签会议", "下周一对齐"),
            ),
            "工作",
        )
        assertTrue(markdown.contains("## 标签买菜"))
        assertTrue(markdown.contains("牛奶和面包"))
        assertTrue(markdown.contains("## 标签会议"))
        assertTrue(markdown.contains("工作"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(TagNotesExport.confirmBody(2, 1).contains("2 条可见的该标签笔记"))
        assertTrue(TagNotesExport.confirmBody(2, 1).contains("尚未解锁"))
        assertTrue(TagNotesExport.resultMessage(2, 0).contains("已导出 2 条"))
        assertEquals(TagNotesExport.EMPTY, TagNotesExport.resultMessage(0, 0))
        assertTrue(TagNotesExport.resultMessage(0, 3).contains("尚未解锁"))
        assertTrue(SettingsSearch.search("导出该标签笔记").any { it.id == "tags" })
    }

    @Test
    fun batchRemoveRecentKeepsNotesAndExplainsEmptySelection() {
        assertEquals("从最近打开移除所选", BatchRemoveRecent.ACTION)
        assertEquals("全选", BatchRemoveRecent.SELECT_ALL)
        assertEquals("取消选择", BatchRemoveRecent.CLEAR_SELECTION)
        assertTrue(BatchRemoveRecent.NONE_SELECTED.contains("还没有选择"))
        assertTrue(BatchRemoveRecent.LOCKED_HINT.contains("解锁"))
        assertTrue(BatchRemoveRecent.KEEP_NOTES.contains("笔记本身仍留在原来的位置"))
        assertEquals(
            listOf("a", "c"),
            BatchRemoveRecent.selectableIds(listOf("a", "b", "c"), setOf("b")),
        )
        assertEquals(
            setOf("a"),
            BatchRemoveRecent.pruneSelection(setOf("a", "b", "gone"), listOf("a", "b"), setOf("b")),
        )
        val none = BatchRemoveRecent.successMessage(BatchRemoveRecentResult(emptyList(), 0))
        assertTrue(none.contains("没有可从最近打开移除"))
        val lockedOnly = BatchRemoveRecent.successMessage(BatchRemoveRecentResult(emptyList(), 2))
        assertTrue(lockedOnly.contains("解锁"))
        val done = BatchRemoveRecent.successMessage(BatchRemoveRecentResult(listOf("a", "b"), 1))
        assertTrue(done.contains("已从最近打开移除 2 条"))
        assertTrue(done.contains("笔记本身还在"))
        assertTrue(done.contains("锁定笔记"))
        val remaining = RecentOpenMath.remove(
            listOf(RecentOpenEntry("a", 3), RecentOpenEntry("b", 2), RecentOpenEntry("c", 1)),
            listOf("b"),
        )
        assertEquals(listOf("a", "c"), remaining.map { it.uuid })
    }
}
