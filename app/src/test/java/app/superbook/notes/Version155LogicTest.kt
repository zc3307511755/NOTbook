package app.superbook.notes

import app.superbook.notes.backup.BackupNotebook
import app.superbook.notes.domain.AllNotesMarkdownImport
import app.superbook.notes.domain.BatchFavorite
import app.superbook.notes.domain.BatchFavoriteResult
import app.superbook.notes.domain.BatchTag
import app.superbook.notes.domain.BatchTagResult
import app.superbook.notes.domain.MarkdownZipImportResult
import app.superbook.notes.domain.NotebookOrder
import app.superbook.notes.domain.NotebookPin
import app.superbook.notes.domain.SettingsSearch
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version155LogicTest {
    @Test
    fun markdownZipImportExplainsLocalNewNotesAndLockedRedirect() {
        assertEquals("导入 Markdown 压缩包", AllNotesMarkdownImport.ACTION)
        assertTrue(AllNotesMarkdownImport.NEVER_OVERWRITE.contains("不会覆盖"))
        assertTrue(AllNotesMarkdownImport.LOCAL_ONLY.contains("不会上传"))
        assertTrue(AllNotesMarkdownImport.EXISTING_STAY.contains("仍然可用"))
        assertTrue(AllNotesMarkdownImport.UNREADABLE_ZIP.contains("现有笔记没有改动"))
        assertEquals(AllNotesMarkdownImport.LOCKED_APP, AllNotesMarkdownImport.refuseIfAppLocked(true, false))
        assertNull(AllNotesMarkdownImport.refuseIfAppLocked(true, true))
        assertTrue(AllNotesMarkdownImport.isMarkdownName("日记/计划.md"))
        assertTrue(AllNotesMarkdownImport.isMarkdownName("note.MARKDOWN"))
        assertFalse(AllNotesMarkdownImport.isMarkdownName("note.txt"))
        assertEquals("日记", AllNotesMarkdownImport.folderName("日记/计划.md"))
        assertNull(AllNotesMarkdownImport.folderName("未分类/随手.md"))
        assertNull(AllNotesMarkdownImport.folderName("根目录.md"))
        assertNull(AllNotesMarkdownImport.normalizePath("../secret.md"))
        assertTrue(AllNotesMarkdownImport.isIgnoredPath("__MACOSX/日记/._计划.md"))
        val message = AllNotesMarkdownImport.resultMessage(
            MarkdownZipImportResult(imported = 2, skipped = 1, redirectedLocked = 1, createdNotebooks = 1),
        )
        assertTrue(message.contains("2"))
        assertTrue(message.contains("跳过了 1"))
        assertTrue(message.contains("未分类"))
        assertTrue(SettingsSearch.search("导入 Markdown").any { it.id == "import-markdown-zip" })
        assertTrue(SettingsSearch.search("压缩包").any { it.id == "import-markdown-zip" })
    }

    @Test
    fun batchFavoriteAndTagExplainLockedSkipAndToggle() {
        assertEquals("收藏", BatchFavorite.ACTION)
        assertEquals("标签", BatchTag.ACTION)
        assertTrue(BatchFavorite.shouldFavorite(listOf(false, true)))
        assertFalse(BatchFavorite.shouldFavorite(listOf(true, true)))
        assertTrue(BatchFavorite.snackbarMessage(BatchFavoriteResult(listOf("a"), 0, true)).contains("已收藏"))
        assertTrue(BatchFavorite.snackbarMessage(BatchFavoriteResult(listOf("a", "b"), 0, false)).contains("取消收藏"))
        assertTrue(BatchFavorite.snackbarMessage(BatchFavoriteResult(emptyList(), 2, true)).contains("解锁"))
        assertTrue(BatchFavorite.snackbarMessage(BatchFavoriteResult(listOf("a"), 1, true)).contains("锁定"))
        assertTrue(BatchTag.snackbarMessage(BatchTagResult(listOf("a"), 0, "工作")).contains("工作"))
        assertTrue(BatchTag.snackbarMessage(BatchTagResult(emptyList(), 1, "工作")).contains("解锁"))
        assertTrue(BatchTag.snackbarMessage(BatchTagResult(listOf("a", "b"), 1, "工作")).contains("锁定"))
    }

    @Test
    fun pinnedNotebooksStayAboveAndMoveInsideEachGroup() {
        assertEquals("置顶笔记本", NotebookPin.ACTION)
        assertEquals("取消置顶", NotebookPin.label(true))
        val pinned = listOf("p1", "p2")
        val unpinned = listOf("u1", "u2")
        assertEquals(listOf("p1", "p2", "u1", "u2"), NotebookOrder.groupedIds(pinned, unpinned))
        assertEquals(pinned, NotebookOrder.groupFor("p2", pinned, unpinned))
        assertEquals(unpinned, NotebookOrder.groupFor("u1", pinned, unpinned))
        assertEquals(listOf("p2", "p1"), NotebookOrder.move(pinned, "p2", -1))
        assertFalse(NotebookOrder.canMoveUp(pinned, "p1"))
        assertFalse(NotebookOrder.canMoveDown(unpinned, "u2"))
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString(
            BackupNotebook.serializer(),
            """{"uuid":"b1","name":"日记","sortOrder":0,"createdAt":1,"updatedAt":1,"deletedAt":null,"encrypted":false,"kdfSaltB64":null,"wrappedDekB64":null,"kdfIterations":1,"revision":1}""",
        )
        assertNull(decoded.pinnedAt)
    }
}
