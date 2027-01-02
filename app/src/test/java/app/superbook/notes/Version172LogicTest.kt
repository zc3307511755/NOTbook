package app.superbook.notes

import app.superbook.notes.domain.BatchRemoveTag
import app.superbook.notes.domain.BatchRemoveTagResult
import app.superbook.notes.domain.BatchUnfavorite
import app.superbook.notes.domain.BatchUnfavoriteResult
import app.superbook.notes.domain.FavoriteExport
import app.superbook.notes.domain.FavoriteExportItem
import app.superbook.notes.domain.SettingsSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version172LogicTest {
    @Test
    fun batchUnfavoriteSelectsVisibleUnlockedNotesAndExplainsEmptySelection() {
        assertEquals("取消收藏所选", BatchUnfavorite.ACTION)
        assertEquals("全选", BatchUnfavorite.SELECT_ALL)
        assertEquals("取消选择", BatchUnfavorite.CLEAR_SELECTION)
        assertTrue(BatchUnfavorite.NONE_SELECTED.contains("还没有选择"))
        assertTrue(BatchUnfavorite.LOCKED_HINT.contains("解锁"))
        assertEquals(
            listOf("a", "c"),
            BatchUnfavorite.selectableIds(listOf("a", "b", "c"), setOf("b")),
        )
        assertEquals(
            setOf("a"),
            BatchUnfavorite.pruneSelection(setOf("a", "b", "gone"), listOf("a", "b"), setOf("b")),
        )
        val none = BatchUnfavorite.successMessage(BatchUnfavoriteResult(emptyList(), 0))
        assertTrue(none.contains("没有可取消收藏"))
        val lockedOnly = BatchUnfavorite.successMessage(BatchUnfavoriteResult(emptyList(), 2))
        assertTrue(lockedOnly.contains("解锁"))
        val done = BatchUnfavorite.successMessage(BatchUnfavoriteResult(listOf("a", "b"), 1))
        assertTrue(done.contains("已取消收藏 2 条"))
        assertTrue(done.contains("原来的笔记本"))
        assertTrue(done.contains("锁定笔记"))
        assertTrue(SettingsSearch.search("取消收藏所选").any { it.id == "favorites" })
        assertTrue(SettingsSearch.search("导出收藏").any { it.id == "export-favorites" })
    }

    @Test
    fun favoriteExportWritesLocalMarkdownAndRefusesEmptyOrLockedApp() {
        assertEquals("导出收藏", FavoriteExport.ACTION)
        assertEquals("superbook-favorites.md", FavoriteExport.FILE_NAME)
        assertTrue(FavoriteExport.EMPTY.contains("没有写出文件"))
        assertTrue(FavoriteExport.NOT_BACKUP.contains("不是加密备份"))
        assertTrue(FavoriteExport.LOCAL_ONLY.contains("不会上传笔记"))
        assertTrue(FavoriteExport.VISIBLE_ONLY.contains("锁定笔记本"))
        assertNull(FavoriteExport.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertNull(FavoriteExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(FavoriteExport.LOCKED_APP, FavoriteExport.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertTrue(FavoriteExport.LOCKED_APP.contains("解锁"))
        assertFalse(FavoriteExport.LOCKED_APP.contains("工作会议"))
        val markdown = FavoriteExport.markdown(
            listOf(
                FavoriteExportItem("买菜", "牛奶和面包"),
                FavoriteExportItem("会议", "下周一对齐"),
            ),
        )
        assertTrue(markdown.contains("## 买菜"))
        assertTrue(markdown.contains("牛奶和面包"))
        assertTrue(markdown.contains("## 会议"))
        assertTrue(markdown.contains("下周一对齐"))
        assertTrue(markdown.contains("不是加密备份"))
        assertTrue(FavoriteExport.confirmBody(2, 1).contains("2 条可见收藏"))
        assertTrue(FavoriteExport.confirmBody(2, 1).contains("尚未解锁"))
        assertTrue(FavoriteExport.resultMessage(2, 0).contains("已导出 2 条"))
        assertEquals(FavoriteExport.EMPTY, FavoriteExport.resultMessage(0, 0))
        assertTrue(FavoriteExport.resultMessage(0, 3).contains("尚未解锁"))
        assertTrue(SettingsSearch.search("导出收藏").any { it.id == "export-favorites" })
    }

    @Test
    fun batchRemoveTagKeepsNotesAndOtherTags() {
        assertEquals("从所选笔记移除标签", BatchRemoveTag.ACTION)
        assertEquals("全选", BatchRemoveTag.SELECT_ALL)
        assertEquals("取消选择", BatchRemoveTag.CLEAR_SELECTION)
        assertTrue(BatchRemoveTag.NONE_SELECTED.contains("还没有选择"))
        assertTrue(BatchRemoveTag.LOCKED_HINT.contains("解锁"))
        assertTrue(BatchRemoveTag.KEEP_NOTES.contains("笔记本身和其他标签都会留下"))
        assertEquals(
            listOf("a", "c"),
            BatchRemoveTag.selectableIds(listOf("a", "b", "c"), setOf("b")),
        )
        assertEquals(
            setOf("a"),
            BatchRemoveTag.pruneSelection(setOf("a", "b", "gone"), listOf("a", "b"), setOf("b")),
        )
        val none = BatchRemoveTag.successMessage(BatchRemoveTagResult(emptyList(), 0, "工作"))
        assertTrue(none.contains("没有可移除标签"))
        val lockedOnly = BatchRemoveTag.successMessage(BatchRemoveTagResult(emptyList(), 2, "工作"))
        assertTrue(lockedOnly.contains("解锁"))
        val done = BatchRemoveTag.successMessage(BatchRemoveTagResult(listOf("a", "b"), 1, "工作"))
        assertTrue(done.contains("已从 2 条笔记移除标签「工作」"))
        assertTrue(done.contains("笔记和其他标签都还在"))
        assertTrue(done.contains("锁定笔记"))
        assertTrue(SettingsSearch.search("从所选笔记移除标签").any { it.id == "tags" })
        assertTrue(SettingsSearch.search("删除未使用的标签").any { it.id == "tags" })
    }
}
