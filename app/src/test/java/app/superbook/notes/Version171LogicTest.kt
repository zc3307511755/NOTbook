package app.superbook.notes

import app.superbook.notes.domain.BatchUnarchive
import app.superbook.notes.domain.BatchUnarchiveResult
import app.superbook.notes.domain.NoteHistory
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.UnusedTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version171LogicTest {
    @Test
    fun batchUnarchiveSelectsVisibleUnlockedNotesAndExplainsEmptySelection() {
        assertEquals("取消归档所选", BatchUnarchive.ACTION)
        assertEquals("全选", BatchUnarchive.SELECT_ALL)
        assertEquals("取消选择", BatchUnarchive.CLEAR_SELECTION)
        assertTrue(BatchUnarchive.NONE_SELECTED.contains("还没有选择"))
        assertTrue(BatchUnarchive.LOCKED_HINT.contains("解锁"))
        assertEquals(
            listOf("a", "c"),
            BatchUnarchive.selectableIds(listOf("a", "b", "c"), setOf("b")),
        )
        assertEquals(
            setOf("a"),
            BatchUnarchive.pruneSelection(setOf("a", "b", "gone"), listOf("a", "b"), setOf("b")),
        )
        val none = BatchUnarchive.successMessage(BatchUnarchiveResult(emptyList(), 0, 0))
        assertTrue(none.contains("没有可取消归档"))
        val lockedOnly = BatchUnarchive.successMessage(BatchUnarchiveResult(emptyList(), 2, 0))
        assertTrue(lockedOnly.contains("解锁"))
        val done = BatchUnarchive.successMessage(BatchUnarchiveResult(listOf("a", "b"), 1, 1))
        assertTrue(done.contains("已取消归档 2 条"))
        assertTrue(done.contains("锁定笔记"))
        assertTrue(done.contains("原来的笔记本已不在"))
        assertTrue(SettingsSearch.search("取消归档所选").any { it.id == "archive" })
        assertTrue(SettingsSearch.search("取消归档").any { it.id == "archive" })
    }

    @Test
    fun unusedTagsIgnoreLockedArchivedAndTrashAttachments() {
        assertEquals("删除未使用的标签", UnusedTags.ACTION)
        assertTrue(UnusedTags.EMPTY.contains("没有未使用的标签"))
        assertTrue(UnusedTags.EMPTY.contains("没有删除"))
        assertTrue(UnusedTags.KEEP_NOTES.contains("不会删除任何笔记"))
        assertTrue(UnusedTags.DEFINITION.contains("已归档"))
        assertTrue(UnusedTags.DEFINITION.contains("回收站"))
        assertTrue(UnusedTags.DEFINITION.contains("锁定笔记本"))
        assertTrue(UnusedTags.confirmBody(3).contains("3 个未使用的标签"))
        assertTrue(UnusedTags.successMessage(2).contains("笔记没有改动"))
        assertNull(UnusedTags.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(UnusedTags.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(UnusedTags.LOCKED_APP, UnusedTags.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(UnusedTags.LOCKED_APP.contains("解锁"))
        assertFalse(UnusedTags.LOCKED_APP.contains("工作会议"))
        assertEquals(
            listOf("unused"),
            UnusedTags.unusedIds(listOf("used-live", "used-locked", "unused"), listOf("used-live", "used-locked")),
        )
        assertTrue(SettingsSearch.search("删除未使用的标签").any { it.id == "tags" })
        assertTrue(SettingsSearch.search("复制标签").any { it.id == "tags" })
        assertTrue(SettingsSearch.search("导出标签").any { it.id == "export-tags" })
    }

    @Test
    fun clearHistoryKeepsCurrentNoteAndStaysLocal() {
        assertEquals("清除历史版本", NoteHistory.CLEAR)
        assertTrue(NoteHistory.CLEAR_BODY.contains("当前标题和正文不会改变"))
        assertTrue(NoteHistory.CLEAR_BODY.contains("不会上传"))
        assertTrue(NoteHistory.CLEAR_EMPTY.contains("还没有历史版本"))
        assertTrue(NoteHistory.CLEARED.contains("当前标题和正文没有改变"))
        assertTrue(NoteHistory.LOCKED.contains("清除"))
        assertTrue(NoteHistory.LOCKED.contains("解锁"))
        assertTrue(NoteHistory.PRIVACY.contains("不会上传"))
        assertEquals(NoteHistory.CLEAR_EMPTY, NoteHistory.clearEmptyOrNull(0))
        assertNull(NoteHistory.clearEmptyOrNull(2))
        assertEquals("恢复这个版本", NoteHistory.RESTORE)
        assertTrue(SettingsSearch.search("清除历史版本").any { it.id == "note-history" })
        assertTrue(SettingsSearch.search("历史版本").any { it.id == "note-history" })
    }
}
