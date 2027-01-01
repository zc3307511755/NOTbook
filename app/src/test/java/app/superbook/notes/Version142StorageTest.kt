package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version142StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        repo = NotesRepository(db, AttachmentStore(context), SettingsStore(context), UnlockSession())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun recoveryKeyUnlocksNotebookAndIsNotStoredInPlaintext() = runBlocking {
        val notebook = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "恢复测试"))),
        )
        val recovery = repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        val stored = repo.getNotebook(notebook.uuid)!!
        assertTrue(stored.encrypted)
        assertTrue(stored.recoveryWrappedDek != null)
        assertFalse(stored.recoveryWrappedDek!!.contentEquals(recovery.encodeToByteArray()))
        repo.session.lockNotebook(notebook.uuid)
        assertFalse(repo.unlockNotebookWithRecovery(notebook.uuid, "0000-0000-0000-0000-0000-0000-0000-0000"))
        assertTrue(repo.unlockNotebookWithRecovery(notebook.uuid, recovery))
        assertEquals("恢复测试", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
        repo.session.lockNotebook(notebook.uuid)
        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
    }

    @Test
    fun markdownImportCreatesNewNoteWithoutOverwriting() = runBlocking {
        val existing = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原来的笔记"))))
        val markdown = MarkdownCodec.exportDocument(
            NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "导入标题", heading = true),
                    NoteBlock.Todo(text = "新待办", checked = false),
                ),
            ),
        )
        val importedDoc = MarkdownCodec.importAsNewDocument(markdown)
        val imported = repo.createNote(document = importedDoc)
        assertNotEquals(existing.uuid, imported.uuid)
        assertEquals("原来的笔记", repo.decodeDocument(repo.getNote(existing.uuid)!!).plainText())
        assertEquals("导入标题", repo.decodeDocument(imported).titleFromFirstLine())
        val all = repo.allNotes().filter { it.deletedAt == null }
        assertEquals(2, all.size)
    }
}
