package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageRoomTest {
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

    @Test
    fun movingBetweenNotebooksRewritesAttachmentBytes() = runBlocking {
        val secret = repo.createNotebook("私密")
        repo.encryptNotebook(secret.uuid, "pw-secret".toCharArray())
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密"))))
        repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "hello-image".encodeToByteArray())
        val doc = repo.decodeDocument(repo.getNote(note.uuid)!!)
        repo.saveNote(note.uuid, doc, secret.uuid, "sand")
        val stored = repo.attachmentsFor(note.uuid).single()
        assertTrue(stored.encrypted)
        assertTrue(stored.relativePath.endsWith(".sbx"))
        val plain = files.readBytes(stored.relativePath, repo.session.notebookKey(secret.uuid))
        assertEquals("hello-image", plain.decodeToString())

        repo.saveNote(note.uuid, doc, null, "sand")
        val moved = repo.attachmentsFor(note.uuid).single()
        assertTrue(!moved.encrypted)
        assertEquals("hello-image", files.readBytes(moved.relativePath, null).decodeToString())
    }

    @Test
    fun lockedNotebookRejectsSave() = runBlocking {
        val secret = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原文"))),
        )
        repo.encryptNotebook(secret.uuid, "pw-secret".toCharArray())
        val before = repo.getNote(note.uuid)!!.bodyJson
        repo.session.lockNotebook(secret.uuid)
        try {
            repo.saveNote(
                note.uuid,
                NoteDocument(listOf(NoteBlock.Paragraph(text = "覆盖"))),
                secret.uuid,
                "sand",
            )
            fail("locked notebook should reject save")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("解锁"))
        }
        assertEquals(before, repo.getNote(note.uuid)!!.bodyJson)
    }
}
