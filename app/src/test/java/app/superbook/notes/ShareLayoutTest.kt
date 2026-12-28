package app.superbook.notes

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.ui.share.ShareLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLayoutTest {
    @Test
    fun dropsDuplicatedTitleLine() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "第一行标题\n第二行正文"),
                NoteBlock.Todo(text = "买牛奶"),
            ),
        )
        val body = ShareLayout.bodyBlocks(doc)
        assertEquals(2, body.size)
        assertEquals("第二行正文", body[0].plainText())
        assertEquals("买牛奶", body[1].plainText())
    }

    @Test
    fun keepsAttachmentBeforeTitleText() {
        val doc = NoteDocument(
            listOf(
                NoteBlock.Attachment(attachmentId = "img", kind = app.superbook.notes.domain.model.AttachmentKind.IMAGE),
                NoteBlock.Paragraph(text = "照片说明"),
            ),
        )
        val body = ShareLayout.bodyBlocks(doc)
        assertTrue(body.first() is NoteBlock.Attachment)
        assertEquals(2, body.size)
        assertEquals("照片说明", body[1].plainText())
    }
}
