package app.superbook.notes

import app.superbook.notes.domain.CalendarNoteStamp
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.NoteTemplates
import app.superbook.notes.domain.PdfExportKind
import app.superbook.notes.domain.PdfExportPlan
import app.superbook.notes.domain.SearchFilterMath
import app.superbook.notes.domain.SearchFilters
import app.superbook.notes.domain.SearchableNote
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Version140LogicTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

    @Test
    fun calendarGroupsByLocalDayAndHidesInvisibleNotes() {
        val created = CalendarNotes.localNoon(2026, 12, 31, shanghai)
        val updated = CalendarNotes.localNoon(2027, 1, 1, shanghai)
        val notes = listOf(
            CalendarNoteStamp("a", created, updated, visible = true),
            CalendarNoteStamp("locked", created, updated, visible = false),
        )
        val createdMarks = CalendarNotes.monthMarks(notes, 2026, 12, CalendarTimeMode.CREATED, shanghai)
        assertEquals(1, createdMarks.single { it.day == 31 }.count)
        val updatedOnFirst = CalendarNotes.notesOnDay(notes, 2027, 1, 1, CalendarTimeMode.UPDATED, shanghai)
        assertEquals(listOf("a"), updatedOnFirst.map { it.uuid })
        assertTrue(CalendarNotes.notesOnDay(notes, 2026, 12, 31, CalendarTimeMode.CREATED, shanghai).none { it.uuid == "locked" })
    }

    @Test
    fun templateOnlyInitializesNewNote() {
        val diary = NoteTemplates.builtIns.first { it.name == "日记" }.document
        val inserted = NoteTemplates.initializeNewNote(diary)
        assertTrue(inserted.plainText().contains("日记"))
        assertEquals(null, NoteTemplates.applyOnlyWhenCreating(existingBodyBlank = false, diary))
        assertTrue(NoteTemplates.builtIns.map { it.name }.containsAll(listOf("日记", "周计划", "月计划", "会议记录", "学习笔记", "读书笔记", "项目记录", "购物清单")))
    }

    @Test
    fun tagFilterKeepsVisibleNotesAndDropsLockedOnes() {
        val visible = SearchableNote("n1", "book", pinned = false, favorite = true, hasReminder = false, attachmentKinds = setOf("IMAGE"), tagUuids = setOf("work"), visible = true)
        val locked = visible.copy(uuid = "n2", visible = false)
        val filters = SearchFilters(tagUuids = setOf("work"), favoriteOnly = true, attachmentKind = "IMAGE")
        assertTrue(SearchFilterMath.matches(visible, filters))
        assertFalse(SearchFilterMath.matches(locked, filters))
        assertFalse(SearchFilterMath.matches(visible.copy(tagUuids = emptySet()), filters))
    }

    @Test
    fun pdfPlanEmbedsImagesAndListsMediaAttachments() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "标题", heading = true),
                NoteBlock.Todo(text = "买牛奶", checked = true),
                NoteBlock.Bullet(text = "一项"),
                NoteBlock.Attachment(attachmentId = "img", kind = AttachmentKind.IMAGE),
                NoteBlock.Attachment(attachmentId = "sig", kind = AttachmentKind.SIGNATURE),
                NoteBlock.Attachment(attachmentId = "vid", kind = AttachmentKind.VIDEO),
                NoteBlock.Attachment(attachmentId = "aud", kind = AttachmentKind.AUDIO),
            ),
        )
        val plan = PdfExportPlan.forDocument(doc)
        assertFalse(plan.encryptedBackup)
        assertTrue(plan.privacyNotice.contains("不是加密备份"))
        assertTrue(plan.items.any { it.kind == PdfExportKind.IMAGE && it.attachmentId == "img" })
        assertTrue(plan.items.any { it.kind == PdfExportKind.SIGNATURE && it.attachmentId == "sig" })
        assertTrue(plan.items.any { it.kind == PdfExportKind.TODO && it.checked })
        assertTrue(plan.items.any { it.kind == PdfExportKind.LIST })
        assertTrue(plan.items.any { it.kind == PdfExportKind.ATTACHMENT_LIST && it.text.contains("视频") })
        assertTrue(plan.items.any { it.kind == PdfExportKind.ATTACHMENT_LIST && it.text.contains("录音") })
        assertTrue(plan.items.none { it.kind == PdfExportKind.IMAGE && it.attachmentId == "vid" })
    }

    @Test
    fun oldParagraphJsonStillOpensWithoutFormattingFields() {
        val raw = """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记","firstLineIndent":false}]}"""
        val doc = NoteDocument.parse(raw)
        val paragraph = doc.blocks.single() as NoteBlock.Paragraph
        assertEquals("旧笔记", paragraph.text)
        assertFalse(paragraph.heading)
        assertFalse(paragraph.bold)
    }
}
