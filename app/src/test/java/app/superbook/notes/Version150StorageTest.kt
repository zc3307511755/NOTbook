package app.superbook.notes

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupService
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.NotePrintPlan
import app.superbook.notes.domain.NotesWidgetMath
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Version150StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var settings: SettingsStore
    private lateinit var files: AttachmentStore
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.inMemory(context)
        settings = SettingsStore(context)
        files = AttachmentStore(context)
        repo = NotesRepository(db, files, settings, UnlockSession())
        runBlocking { settings.setNotesWidgetDefault(null) }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking { settings.setNotesWidgetDefault(null) }
    }

    @Test
    fun notebookOrderPersistsAndSkipsDeletedNotebooks() = runBlocking {
        val first = repo.createNotebook("日记")
        val second = repo.createNotebook("待办")
        val third = repo.createNotebook("灵感")
        assertEquals(listOf(first.uuid, second.uuid, third.uuid), repo.notebooks().first().map { it.uuid })
        repo.moveNotebook(third.uuid, -1)
        assertEquals(listOf(first.uuid, third.uuid, second.uuid), repo.notebooks().first().map { it.uuid })
        repo.moveNotebook(first.uuid, -1)
        assertEquals(listOf(first.uuid, third.uuid, second.uuid), repo.notebooks().first().map { it.uuid })
        repo.deleteNotebook(third.uuid)
        repo.moveNotebook(third.uuid, -1)
        assertEquals(listOf(first.uuid, second.uuid), repo.notebooks().first().map { it.uuid })
        repo.moveNotebook(second.uuid, -1)
        assertEquals(listOf(second.uuid, first.uuid), repo.notebooks().first().map { it.uuid })
        val deleted = repo.getNotebook(third.uuid)!!
        assertTrue(deleted.deletedAt != null)
    }

    @Test
    fun lockedNotebookCanMoveWithoutRevealingNotes() = runBlocking {
        val open = repo.createNotebook("公开")
        val secret = repo.createNotebook("锁住的本")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标题"))),
        )
        repo.encryptNotebook(secret.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(secret.uuid)
        assertEquals("锁住的本", repo.getNotebook(secret.uuid)!!.name)
        repo.moveNotebook(secret.uuid, -1)
        assertEquals(listOf(secret.uuid, open.uuid), repo.notebooks().first().map { it.uuid })
        val hidden = repo.getNote(note.uuid)!!
        assertTrue(repo.isNoteLocked(hidden))
        assertEquals("加密笔记", repo.displayTitle(hidden))
        assertFalse(repo.displayTitle(hidden).contains("秘密"))
        val opened = runCatching { repo.requireOpenNote(note.uuid) }
        assertTrue(opened.isFailure)
    }

    @Test
    fun backupAndRestoreKeepNotebookOrder() = runBlocking {
        val first = repo.createNotebook("甲")
        val second = repo.createNotebook("乙")
        val third = repo.createNotebook("丙")
        repo.moveNotebook(third.uuid, -1)
        repo.moveNotebook(third.uuid, -1)
        assertEquals(listOf(third.uuid, first.uuid, second.uuid), repo.notebooks().first().map { it.uuid })
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "v150-order.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)

        val restoredDb = AppDatabase.inMemory(context)
        val restoredRepo = NotesRepository(restoredDb, files, settings, UnlockSession())
        val restore = BackupService(
            restoredRepo,
            files,
            { restoredDb.restoreTxns().upsert(it) },
            { restoredDb.restoreTxns().get(it) },
        )
        restore.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            emptyMap(),
            defaultChoice = ConflictChoice.OVERWRITE,
        )
        assertEquals(listOf(third.uuid, first.uuid, second.uuid), restoredRepo.notebooks().first().map { it.uuid })
        restoredDb.close()
    }

    @Test
    fun notesWidgetChoicePersistsAndFallsBackWhenUnset() = runBlocking {
        settings.setNotesWidgetDefault(null)
        assertEquals(NotesWidgetMath.AUTO, settings.current().notesWidgetDefault)
        settings.setNotesWidgetChoice(12, "book-a")
        settings.setNotesWidgetDefault("book-b")
        val stored = settings.current()
        assertEquals("book-b", stored.notesWidgetDefault)
        assertEquals("book-b", settings.notesChoiceFor(stored, 12))
        settings.setNotesWidgetChoice(12, "book-a")
        val mixed = settings.current()
        assertEquals("book-a", settings.notesChoiceFor(mixed, 12))
        assertEquals("book-b", settings.notesChoiceFor(mixed, 99))
        settings.setNotesWidgetDefault(null)
        assertEquals(NotesWidgetMath.AUTO, settings.notesChoiceFor(settings.current(), 12))
    }

    @Test
    fun lockedNoteCannotPrintUntilUnlockedAndPrintDoesNotChangeNote() = runBlocking {
        val notebook = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "打印这篇"))),
        )
        val before = repo.decodeDocument(repo.getNote(note.uuid)!!).plainText()
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val refused = runCatching { repo.requireOpenNote(note.uuid) }
        assertTrue(refused.isFailure)
        assertEquals(NotePrintPlan.LOCKED, NotePrintPlan.refuseIfLocked(false, repo.isNoteLocked(repo.getNote(note.uuid)!!)))
        assertEquals(before, "打印这篇")
        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
        val opened = repo.requireOpenNote(note.uuid)
        assertEquals("打印这篇", repo.decodeDocument(opened).plainText())
        assertNull(repo.getNote(note.uuid)?.deletedAt)
        assertEquals(before, repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }
}
