package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageRoomTest {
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
    fun saveSearchTrashAndHideEncryptedNotes() = runBlocking {
        repo.seedIfNeeded()
        val notebook = repo.createNotebook("工作")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "季度计划"))),
        )
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "季度计划"))), notebook.uuid, "sand")
        assertEquals(1, repo.search("季度").size)
        assertEquals(1, repo.search("工作").size)

        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        assertTrue(repo.search("季度").isEmpty())
        assertTrue(repo.observeTimeline().first().none { it.uuid == note.uuid })

        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
        assertEquals(1, repo.search("季度").size)

        repo.moveToTrash(note.uuid)
        assertTrue(repo.observeTimeline().first().none { it.uuid == note.uuid })
        repo.restore(note.uuid)
        repo.permanentlyDelete(note.uuid)
        assertEquals(null, repo.getNote(note.uuid))
    }
}
