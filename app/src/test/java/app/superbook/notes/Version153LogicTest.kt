package app.superbook.notes

import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.NoteFindReplace
import app.superbook.notes.domain.NoteHistory
import app.superbook.notes.domain.PdfExportKind
import app.superbook.notes.domain.PdfExportPlan
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version153LogicTest {
    @Test
    fun findAndReplaceStaysInsideTheOpenNoteAndExplainsResults() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "会议计划"),
                NoteBlock.Todo(text = "核对计划"),
                NoteBlock.Table(rows = listOf(listOf("计划", "人"), listOf("出发", "林"))),
                NoteBlock.Attachment(attachmentId = "img-1", kind = AttachmentKind.IMAGE, caption = "计划封面"),
                NoteBlock.Divider(),
            ),
        )
        assertEquals(4, NoteFindReplace.matches(doc, "计划").size)
        val one = NoteFindReplace.replaceCurrent(doc, "计划", "安排", 0)
        assertEquals(1, one.replaced)
        assertEquals("已替换 1 处", one.message)
        assertEquals("会议安排", (one.document.blocks[0] as NoteBlock.Paragraph).text)
        assertEquals("核对计划", (one.document.blocks[1] as NoteBlock.Todo).text)
        val all = NoteFindReplace.replaceAll(doc, "计划", "安排")
        assertEquals(4, all.replaced)
        assertEquals("已替换 4 处", all.message)
        assertTrue(all.document.plainText().contains("安排"))
        assertFalse(all.document.plainText().contains("计划"))
        assertEquals("img-1", (all.document.blocks[3] as NoteBlock.Attachment).attachmentId)
        val missing = NoteFindReplace.replaceAll(doc, "没有这个词", "x")
        assertEquals(0, missing.replaced)
        assertEquals(NoteFindReplace.NO_MATCH, missing.message)
        val empty = NoteFindReplace.replaceAll(doc, "  ", "x")
        assertEquals(NoteFindReplace.EMPTY_QUERY, empty.message)
        val locked = NoteFindReplace.replaceAll(doc, "计划", "安排", locked = true)
        assertEquals(NoteFindReplace.LOCKED, locked.message)
        assertEquals(doc, locked.document)
        assertTrue(NoteFindReplace.LOCKED.contains("解锁"))
        assertEquals("替换", NoteFindReplace.REPLACE)
        assertEquals("全部替换", NoteFindReplace.REPLACE_ALL)
    }

    @Test
    fun dividerRoundTripsThroughMarkdownAndOldNotesStayReadable() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "上一段"),
                NoteBlock.Divider(),
                NoteBlock.Paragraph(text = "下一段"),
            ),
        )
        val markdown = MarkdownCodec.exportDocument(doc)
        assertTrue(markdown.contains("---"))
        val imported = MarkdownCodec.importAsNewDocument(markdown)
        assertTrue(imported.blocks.any { it is NoteBlock.Divider })
        assertEquals("上一段", imported.blocks.first().plainText())
        assertEquals("下一段", imported.blocks.last().plainText())
        val old = """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记没有分割线","firstLineIndent":false,"heading":false,"bold":false,"italic":false}]}"""
        val parsed = NoteDocument.parse(old)
        assertEquals("旧笔记没有分割线", parsed.blocks.single().plainText())
        assertFalse(parsed.hasDivider())
        val stored = NoteDocument.stringify(doc)
        assertTrue(NoteDocument.parse(stored).hasDivider())
        val plan = PdfExportPlan.forDocument(doc)
        assertTrue(plan.items.any { it.kind == PdfExportKind.DIVIDER })
        assertTrue(MarkdownCodec.isHorizontalRule("---"))
        assertTrue(MarkdownCodec.isHorizontalRule("***"))
        assertFalse(MarkdownCodec.isHorizontalRule("| --- | --- |"))
    }

    @Test
    fun historyCopyStaysLocalAndCapsAtTen() {
        assertEquals("历史版本", NoteHistory.MENU)
        assertEquals(10, NoteHistory.LIMIT)
        assertTrue(NoteHistory.LOCKED.contains("解锁"))
        assertTrue(NoteHistory.PRIVACY.contains("不会上传"))
        assertTrue(NoteHistory.EMPTY.contains("还没有"))
        assertTrue(NoteHistory.shouldKeepSnapshot("旧内容", null))
        assertFalse(NoteHistory.shouldKeepSnapshot("旧内容", "旧内容"))
        assertFalse(NoteHistory.shouldKeepSnapshot("   ", null))
        assertEquals(2, NoteHistory.trimToLimit(12))
        assertEquals(0, NoteHistory.trimToLimit(10))
        assertTrue(NoteHistory.RESTORED.contains("再恢复"))
    }
}
