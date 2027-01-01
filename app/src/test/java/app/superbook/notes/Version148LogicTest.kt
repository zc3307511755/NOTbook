package app.superbook.notes

import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.PdfExportPlan
import app.superbook.notes.domain.ReminderSnooze
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version148LogicTest {
    @Test
    fun underlineAndStrikethroughAreOptionalAndOldNotesStillOpen() {
        val old = """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记","firstLineIndent":false,"heading":false,"bold":false,"italic":false}]}"""
        val parsed = NoteDocument.parse(old)
        val paragraph = parsed.blocks.single() as NoteBlock.Paragraph
        assertEquals("旧笔记", paragraph.text)
        assertFalse(paragraph.underline)
        assertFalse(paragraph.strikethrough)

        val styled = NoteDocument(listOf(NoteBlock.Paragraph(text = "重点")))
            .toggleUnderlineOnLastTextBlock()
            .toggleStrikethroughOnLastTextBlock()
        val next = styled.blocks.single() as NoteBlock.Paragraph
        assertTrue(next.underline)
        assertTrue(next.strikethrough)
        assertEquals("重点", next.text)
        val roundTrip = NoteDocument.parse(NoteDocument.stringify(styled))
        val restored = roundTrip.blocks.single() as NoteBlock.Paragraph
        assertTrue(restored.underline)
        assertTrue(restored.strikethrough)
    }

    @Test
    fun markdownKeepsUnderlineAndStrikethroughWithLocalConvention() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "下划线句", underline = true),
                NoteBlock.Todo(text = "删除线待办", strikethrough = true),
                NoteBlock.Quote(text = "两种都有", underline = true, strikethrough = true, bold = true),
            ),
        )
        val markdown = MarkdownCodec.exportDocument(doc)
        assertTrue(markdown.contains("<u>下划线句</u>"))
        assertTrue(markdown.contains("~~删除线待办~~"))
        val imported = MarkdownCodec.importAsNewDocument(markdown)
        assertEquals("下划线句", (imported.blocks[0] as NoteBlock.Paragraph).text)
        assertTrue((imported.blocks[0] as NoteBlock.Paragraph).underline)
        assertEquals("删除线待办", (imported.blocks[1] as NoteBlock.Todo).text)
        assertTrue((imported.blocks[1] as NoteBlock.Todo).strikethrough)
        val quote = imported.blocks[2] as NoteBlock.Quote
        assertEquals("两种都有", quote.text)
        assertTrue(quote.underline)
        assertTrue(quote.strikethrough)
        assertTrue(quote.bold)
        assertTrue(MarkdownCodec.UNDERLINE_CONVENTION.contains("<u>文字</u>"))
        val leftover = MarkdownCodec.importAsNewDocument("<u>可见文字</u>")
        assertEquals("可见文字", leftover.blocks.single().plainText())
    }

    @Test
    fun pdfPlanCarriesUnderlineAndStrikethrough() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "标题行", heading = true),
                NoteBlock.Paragraph(text = "正文", underline = true, strikethrough = true, bold = true),
                NoteBlock.Todo(text = "待办", underline = true),
            ),
        )
        val plan = PdfExportPlan.forDocument(doc)
        val body = plan.items.first { it.text == "正文" }
        assertTrue(body.underline)
        assertTrue(body.strikethrough)
        assertTrue(body.bold)
        val todo = plan.items.first { it.text == "待办" }
        assertTrue(todo.underline)
    }

    @Test
    fun editorTextSizeDefaultsToStandardAndSettingsSearchFindsIt() {
        assertEquals(EditorTextSize.STANDARD, EditorTextSize.normalize(null))
        assertEquals("标准", EditorTextSize.label(null))
        assertEquals(17f, EditorTextSize.bodySp(EditorTextSize.STANDARD))
        assertEquals(15f, EditorTextSize.bodySp(EditorTextSize.SMALL))
        assertEquals(20f, EditorTextSize.bodySp(EditorTextSize.LARGE))
        assertEquals(EditorTextSize.STANDARD, EditorTextSize.normalize("nope"))
        assertTrue(SettingsSearch.search("文字大小").any { it.id == "editor-text-size" })
        assertTrue(SettingsSearch.search("字号").any { it.title.contains("文字大小") })
        assertTrue(SettingsSearch.search("稍后").any { it.id == "reminders" })
    }

    @Test
    fun snoozeHidesLockedNoteContentAndUsesChineseActions() {
        assertEquals(listOf("10 分钟后", "1 小时后"), ReminderSnooze.actionLabels())
        assertTrue(ReminderSnooze.hidesNoteContent(appLockOn = true, notebookLocked = false))
        assertTrue(ReminderSnooze.hidesNoteContent(appLockOn = false, notebookLocked = true))
        assertFalse(ReminderSnooze.hidesNoteContent(appLockOn = false, notebookLocked = false))
        assertEquals("笔记提醒", ReminderSnooze.noteTitle("私密标题", hideContent = true))
        assertEquals("点击打开这条笔记", ReminderSnooze.noteText(hideContent = true))
        assertEquals("私密标题", ReminderSnooze.noteTitle("私密标题", hideContent = false))
        assertFalse(ReminderSnooze.noteTitle("私密标题", hideContent = true).contains("私密"))
        assertFalse(ReminderSnooze.noteText(hideContent = true).contains("私密"))
        assertTrue(ReminderSnooze.SCHEDULE_NOTICE.contains("不保证"))
        assertEquals(10 * 60_000L, ReminderSnooze.delayMs(ReminderSnooze.TEN_MINUTES))
        assertEquals(60 * 60_000L, ReminderSnooze.delayMs(ReminderSnooze.ONE_HOUR))
        assertTrue(ReminderSnooze.isSupportedDelay(10))
        assertTrue(ReminderSnooze.isSupportedDelay(60))
        assertFalse(ReminderSnooze.isSupportedDelay(5))
    }
}
