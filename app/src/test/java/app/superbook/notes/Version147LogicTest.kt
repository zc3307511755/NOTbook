package app.superbook.notes

import app.superbook.notes.domain.NoteDuplicate
import app.superbook.notes.domain.NoteWordCount
import app.superbook.notes.domain.ShareIntake
import app.superbook.notes.domain.ShareStreamKind
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version147LogicTest {
    @Test
    fun wordCountUsesVisibleTextAndSkipsMarkupAndLockedCopy() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "看[手册](https://example.com)和正文", bold = true),
                NoteBlock.Todo(text = "待办一项"),
                NoteBlock.Table(rows = listOf(listOf("列A", "列B"), listOf("1", "2"))),
                NoteBlock.Attachment(attachmentId = "img-1", kind = AttachmentKind.IMAGE, caption = "封面"),
            ),
        )
        val visible = NoteWordCount.visibleText(doc)
        assertTrue(visible.contains("手册"))
        assertFalse(visible.contains("https://example.com"))
        assertFalse(visible.contains("[手册]"))
        assertTrue(visible.contains("封面"))
        assertFalse(visible.contains("[图片]"))
        assertTrue(NoteWordCount.count(doc) > 0)
        assertTrue(NoteWordCount.count(doc) < doc.charCount())
        assertEquals("字数 ${NoteWordCount.count(doc)}", NoteWordCount.label(doc))
        assertTrue(NoteWordCount.label(doc).startsWith("字数"))
        assertEquals(0, NoteWordCount.count(NoteDocument.empty()))
    }

    @Test
    fun duplicateTitleMarksCopyAndKeepsFormattingTables() {
        assertEquals("会议 副本", NoteDuplicate.copyTitle("会议"))
        assertEquals("副本", NoteDuplicate.copyTitle(""))
        assertEquals("副本", NoteDuplicate.copyTitle("无标题笔记"))
        val source = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "会议", heading = true, bold = true),
                NoteBlock.Quote(text = "引用", italic = true),
                NoteBlock.Table(rows = listOf(listOf("事项", "人"), listOf("核对", "林"))),
                NoteBlock.Attachment(attachmentId = "old-att", kind = AttachmentKind.IMAGE),
            ),
        )
        val copied = NoteDuplicate.withCopyTitle(NoteDuplicate.withFreshIds(source, mapOf("old-att" to "new-att")))
        assertEquals("会议 副本", copied.titleFromFirstLine())
        val paragraph = copied.blocks[0] as NoteBlock.Paragraph
        assertTrue(paragraph.heading)
        assertTrue(paragraph.bold)
        assertEquals(listOf("事项", "人"), (copied.blocks[2] as NoteBlock.Table).rows[0])
        assertEquals("new-att", (copied.blocks[3] as NoteBlock.Attachment).attachmentId)
        assertTrue(copied.blocks[0].id != source.blocks[0].id)
        assertEquals(NoteDuplicate.LOCKED, "请先解锁后再复制笔记")
    }

    @Test
    fun shareIntakeClassifiesFilesAndHonorsLocks() {
        assertTrue(ShareIntake.isShareAction(ShareIntake.ACTION_SEND))
        assertTrue(ShareIntake.isShareAction(ShareIntake.ACTION_SEND_MULTIPLE))
        assertFalse(ShareIntake.isShareAction("android.intent.action.VIEW"))
        assertEquals(ShareStreamKind.IMAGE, ShareIntake.classify("image/png", "shot.png"))
        assertEquals(ShareStreamKind.MARKDOWN, ShareIntake.classify("text/plain", "日记.md"))
        assertEquals(ShareStreamKind.MARKDOWN, ShareIntake.classify("text/markdown", "note"))
        assertEquals(ShareStreamKind.PLAIN_TEXT, ShareIntake.classify("text/plain", "notes.txt"))
        assertEquals(ShareStreamKind.UNSUPPORTED, ShareIntake.classify("application/pdf", "a.pdf"))
        assertEquals(ShareIntake.LOCKED_APP, ShareIntake.refuseIfAppLocked(lockEnabled = true, appUnlocked = false))
        assertNull(ShareIntake.refuseIfAppLocked(lockEnabled = true, appUnlocked = true))
        assertNull(ShareIntake.refuseIfAppLocked(lockEnabled = false, appUnlocked = false))
        assertEquals(ShareIntake.LOCKED_NOTEBOOK, ShareIntake.refuseIfNotebookLocked(encrypted = true, unlocked = false))
        assertNull(ShareIntake.refuseIfNotebookLocked(encrypted = true, unlocked = true))
        val markdown = ShareIntake.documentFromText("# 标题\n\n一段", markdown = true)
        assertEquals("标题", markdown.titleFromFirstLine())
        val plain = ShareIntake.documentFromText("第一行\n第二行", markdown = false)
        assertEquals("第一行", plain.blocks.first().plainText())
        assertEquals("主题\n正文", ShareIntake.combineText("主题", "正文"))
        assertTrue(ShareIntake.TOO_LARGE_IMAGE.contains("25 MB"))
        assertTrue(ShareIntake.UNREADABLE.contains("无法读取"))
    }
}
