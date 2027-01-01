package app.superbook.notes

import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.AttachmentDisplay
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.MarkdownLinks
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version143LogicTest {
    @Test
    fun markdownLinkExportImportKeepsLabelAndUrl() {
        val original = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "请看 [文档](https://example.com/notes)"),
                NoteBlock.Todo(text = "打开 [待办页](https://example.com/todo)", checked = false),
                NoteBlock.Quote(text = "来源 [引用](http://example.com/quote)"),
            ),
        )
        val markdown = MarkdownCodec.exportDocument(original)
        assertTrue(markdown.contains("[文档](https://example.com/notes)"))
        assertTrue(markdown.contains("[待办页](https://example.com/todo)"))
        assertTrue(markdown.contains("[引用](http://example.com/quote)"))
        val imported = MarkdownCodec.importAsNewDocument(markdown)
        assertEquals("请看 [文档](https://example.com/notes)", imported.blocks[0].plainText())
        assertEquals("打开 [待办页](https://example.com/todo)", imported.blocks[1].plainText())
        assertEquals("来源 [引用](http://example.com/quote)", imported.blocks[2].plainText())
        val links = MarkdownLinks.findAll(imported.plainText())
        assertEquals(3, links.size)
        assertEquals("https://example.com/notes", links[0].url)
        assertEquals("文档", links[0].label)
    }

    @Test
    fun oldJsonNotesWithoutLinksStillOpen() {
        val old = """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记","firstLineIndent":false,"heading":false,"bold":false,"italic":false}]}"""
        val parsed = NoteDocument.parse(old)
        assertEquals("旧笔记", parsed.blocks.single().plainText())
        assertTrue(MarkdownLinks.findAll(parsed.plainText()).isEmpty())
    }

    @Test
    fun linksOpenOnlyAfterConfirmationAndSafeUrls() {
        assertFalse(MarkdownLinks.shouldOpen(confirmed = false, url = "https://example.com"))
        assertTrue(MarkdownLinks.shouldOpen(confirmed = true, url = "https://example.com"))
        assertFalse(MarkdownLinks.shouldOpen(confirmed = true, url = "javascript:alert(1)"))
        assertFalse(MarkdownLinks.isSafeHttpUrl("file:///sdcard/note.txt"))
        assertTrue(MarkdownLinks.confirmationBody("https://example.com/a").contains("https://example.com/a"))
        assertTrue(MarkdownLinks.confirmationBody("https://example.com/a").contains("确认前不会跳转"))
    }

    @Test
    fun missingAttachmentDisplayIsClearAndDoesNotNeedFileBytes() {
        assertEquals("图片 · 2.0 MB", AttachmentDisplay.rowSummary(AttachmentKind.IMAGE, 2L * 1024L * 1024L, missing = false))
        assertEquals("录音 · 大小未知 · 文件缺失", AttachmentDisplay.rowSummary(AttachmentKind.AUDIO, null, missing = true))
        assertTrue(AttachmentDisplay.missingMessage(recordMissing = false).contains("仍可打开"))
        assertTrue(AttachmentDisplay.missingMessage(recordMissing = true).contains("找不到这个附件"))
        assertEquals("512 B", AttachmentDisplay.formatSize(512))
        assertEquals("✓", AccessibilityCopy.selectedCue())
        assertEquals("全部，已选中", AccessibilityCopy.chipContentDescription("全部", selected = true))
        assertEquals("日记，未选中", AccessibilityCopy.chipContentDescription("日记", selected = false))
    }
}
