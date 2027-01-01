package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.AttachmentDisplay
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version143StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var files: AttachmentStore

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        files = AttachmentStore(context)
        repo = NotesRepository(db, files, SettingsStore(context), UnlockSession())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun markdownImportKeepsLinksAndCreatesNewNote() = runBlocking {
        val existing = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原来的笔记"))))
        val markdown = MarkdownCodec.exportDocument(
            NoteDocument(listOf(NoteBlock.Paragraph(text = "参见 [手册](https://example.com/handbook)"))),
        )
        val imported = repo.createNote(document = MarkdownCodec.importAsNewDocument(markdown))
        assertEquals("原来的笔记", repo.decodeDocument(repo.getNote(existing.uuid)!!).plainText())
        assertEquals("参见 [手册](https://example.com/handbook)", repo.decodeDocument(imported).plainText())
        assertTrue(repo.decodeDocument(imported).plainText().contains("https://example.com/handbook"))
    }

    @Test
    fun missingAttachmentDoesNotPreventOpeningNote() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "带附件的笔记"))))
        val att = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", byteArrayOf(1, 2, 3, 4))
        repo.saveNote(
            note.uuid,
            NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "带附件的笔记"),
                    NoteBlock.Attachment(attachmentId = att.uuid, kind = AttachmentKind.IMAGE),
                ),
            ),
            note.notebookUuid,
            note.paperId,
        )
        val stored = repo.findAttachment(att.uuid)!!
        File(files.root, stored.relativePath).delete()
        val opened = repo.decodeDocument(repo.getNote(note.uuid)!!)
        assertEquals("带附件的笔记", opened.blocks.first().plainText())
        assertTrue(opened.blocks.any { it is NoteBlock.Attachment && it.attachmentId == att.uuid })
        val missingFile = runCatching { files.readableFile(stored.relativePath, null, stored.uuid) }
        assertTrue(missingFile.isFailure)
        assertFalse(files.fileFor(stored.relativePath).isFile)
        assertTrue(AttachmentDisplay.missingMessage(recordMissing = false).contains("仍可打开"))
        assertEquals(
            "图片 · 4 B · 文件缺失",
            AttachmentDisplay.rowSummary(AttachmentKind.IMAGE, stored.sizeBytes, missing = true),
        )
    }
}
