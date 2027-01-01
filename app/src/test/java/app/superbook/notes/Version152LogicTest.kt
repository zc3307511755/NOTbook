package app.superbook.notes

import app.superbook.notes.domain.ArchiveSearch
import app.superbook.notes.domain.FileOpenIntake
import app.superbook.notes.domain.NotePlainCopy
import app.superbook.notes.domain.ShareIntake
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version152LogicTest {
    @Test
    fun archiveSearchMatchesVisibleTitleAndBodyAndExplainsEmptyResults() {
        assertTrue(ArchiveSearch.matches("季度计划", "正文", "季度"))
        assertTrue(ArchiveSearch.matches("标题", "可见正文里有计划", "计划"))
        assertFalse(ArchiveSearch.matches("标题", "正文", "没有"))
        assertTrue(ArchiveSearch.matches("标题", "正文", "  "))
        assertTrue(ArchiveSearch.isArchivedCandidate(deletedAt = null, archivedAt = 10L))
        assertFalse(ArchiveSearch.isArchivedCandidate(deletedAt = null, archivedAt = null))
        assertFalse(ArchiveSearch.isArchivedCandidate(deletedAt = 3L, archivedAt = 10L))
        assertEquals("已归档里没有找到匹配的笔记", ArchiveSearch.EMPTY_TITLE)
        assertTrue(ArchiveSearch.EMPTY_BODY.contains("清除搜索"))
        assertEquals("清除搜索", ArchiveSearch.CLEAR)
        assertTrue(ArchiveSearch.PLACEHOLDER.contains("已归档"))
    }

    @Test
    fun copyFullTextPrefersReadablePlainTextWithoutMarkdownMarkup() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "会议记录", heading = true, bold = true),
                NoteBlock.Paragraph(text = "看[手册](https://example.com)即可"),
                NoteBlock.Todo(text = "核对名单", checked = true),
                NoteBlock.Bullet(text = "带上材料"),
                NoteBlock.Quote(text = "先确认时间"),
                NoteBlock.Code(text = "println(1)"),
                NoteBlock.Table(rows = listOf(listOf("事项", "人"), listOf("核对", "林"))),
                NoteBlock.Attachment(attachmentId = "img-1", kind = AttachmentKind.IMAGE, caption = "封面"),
            ),
        )
        val text = NotePlainCopy.fromDocument(doc)
        assertTrue(text.startsWith("会议记录"))
        assertTrue(text.contains("手册"))
        assertFalse(text.contains("https://example.com"))
        assertFalse(text.contains("[手册]"))
        assertFalse(text.contains("**"))
        assertTrue(text.contains("☑ 核对名单"))
        assertTrue(text.contains("• 带上材料"))
        assertTrue(text.contains("事项\t人"))
        assertTrue(text.contains("核对\t林"))
        assertFalse(text.contains("| 事项 |"))
        assertTrue(text.contains("封面"))
        assertEquals("复制全文", NotePlainCopy.MENU)
        assertEquals("已复制全文", NotePlainCopy.DONE)
        assertTrue(NotePlainCopy.LOCKED.contains("解锁"))
    }

    @Test
    fun fileOpenAcceptsMarkdownAndPlainTextAndHonorsLocks() {
        assertTrue(FileOpenIntake.isViewAction(FileOpenIntake.ACTION_VIEW))
        assertFalse(FileOpenIntake.isViewAction(ShareIntake.ACTION_SEND))
        assertTrue(FileOpenIntake.isFileOpen(FileOpenIntake.ACTION_VIEW, "content"))
        assertTrue(FileOpenIntake.isFileOpen(FileOpenIntake.ACTION_VIEW, "file"))
        assertFalse(FileOpenIntake.isFileOpen(FileOpenIntake.ACTION_VIEW, "superbook"))
        assertFalse(FileOpenIntake.isFileOpen(ShareIntake.ACTION_SEND, "content"))
        assertTrue(FileOpenIntake.isSupported("text/plain", "notes.txt"))
        assertTrue(FileOpenIntake.isSupported("text/markdown", "日记.md"))
        assertTrue(FileOpenIntake.isSupported("application/octet-stream", "plan.markdown"))
        assertTrue(FileOpenIntake.isMarkdown("text/plain", "日记.md"))
        assertFalse(FileOpenIntake.isSupported("application/pdf", "a.pdf"))
        assertFalse(FileOpenIntake.isSupported("image/png", "shot.png"))
        assertEquals(FileOpenIntake.LOCKED_APP, FileOpenIntake.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertNull(FileOpenIntake.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertEquals(FileOpenIntake.LOCKED_NOTEBOOK, FileOpenIntake.refuseIfNotebookLocked(encrypted = true, unlocked = false))
        assertNull(FileOpenIntake.refuseIfNotebookLocked(encrypted = true, unlocked = true))
        assertEquals(FileOpenIntake.UNREADABLE, FileOpenIntake.mapShareError(ShareIntake.UNREADABLE))
        assertEquals(FileOpenIntake.TOO_LARGE, FileOpenIntake.mapShareError("分享的文件过大，无法保存"))
        assertTrue(FileOpenIntake.ERROR_TITLE.contains("无法打开"))
        assertFalse(ShareIntake.isShareAction(FileOpenIntake.ACTION_VIEW))
    }
}
