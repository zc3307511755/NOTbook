package app.superbook.notes

import app.superbook.notes.backup.rewriteAttachmentIds
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupRewriteTest {
    @Test
    fun rewritesCopiedAttachmentIds() {
        val body = """{"blocks":[{"type":"attachment","attachmentId":"old-id","kind":"IMAGE"}]}"""
        val rewritten = rewriteAttachmentIds(body, mapOf("old-id" to "new-id"))
        assertEquals(
            """{"blocks":[{"type":"attachment","attachmentId":"new-id","kind":"IMAGE"}]}""",
            rewritten,
        )
    }
}
