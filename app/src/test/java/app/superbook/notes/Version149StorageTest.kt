package app.superbook.notes

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupCodec
import app.superbook.notes.backup.BackupNote
import app.superbook.notes.backup.BackupPayload
import app.superbook.notes.backup.BackupService
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.EditorLineSpacing
import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Version149StorageTest {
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
        runBlocking {
            settings.setEditorLineSpacing(EditorLineSpacing.STANDARD)
            settings.setEditorTextSize(EditorTextSize.STANDARD)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.setEditorLineSpacing(EditorLineSpacing.STANDARD)
            settings.setEditorTextSize(EditorTextSize.STANDARD)
        }
    }

    @Test
    fun archiveLeavesLiveListsAndUnarchiveReturnsToNotebook() = runBlocking {
        val notebook = repo.createNotebook("工作")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "归档这篇"))),
        )
        repo.favorite(note.uuid, true)
        settings.rememberRecentOpen(note.uuid, 1)
        assertNull(repo.getNote(note.uuid)?.archivedAt)
        repo.archive(note.uuid)
        val archived = repo.getNote(note.uuid)!!
        assertNotNull(archived.archivedAt)
        assertNull(archived.deletedAt)
        assertEquals(notebook.uuid, archived.notebookUuid)
        assertTrue(repo.observeTimeline().first().none { it.uuid == note.uuid })
        assertTrue(repo.notesInNotebook(notebook.uuid).first().none { it.uuid == note.uuid })
        assertTrue(repo.observeFavorites().first().none { it.uuid == note.uuid })
        assertTrue(repo.search("归档").none { it.uuid == note.uuid })
        val cal = Calendar.getInstance()
        assertTrue(
            repo.notesOnCalendarDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
                CalendarTimeMode.UPDATED,
            ).none { it.uuid == note.uuid },
        )
        assertTrue(repo.observeArchived().first().any { it.uuid == note.uuid })
        assertTrue(repo.trash().first().none { it.uuid == note.uuid })
        repo.unarchive(note.uuid)
        val restored = repo.getNote(note.uuid)!!
        assertNull(restored.archivedAt)
        assertEquals(notebook.uuid, restored.notebookUuid)
        assertTrue(repo.observeTimeline().first().any { it.uuid == note.uuid })
        assertTrue(repo.notesInNotebook(notebook.uuid).first().any { it.uuid == note.uuid })
        assertTrue(repo.search("归档").any { it.uuid == note.uuid })
    }

    @Test
    fun lockedNoteCannotArchiveOpenOrUnarchiveUntilUnlocked() = runBlocking {
        val notebook = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标题"))),
        )
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.archive(note.uuid)
        repo.session.lockNotebook(notebook.uuid)
        val archived = repo.getNote(note.uuid)!!
        assertTrue(repo.isNoteLocked(archived))
        assertEquals("加密笔记", repo.displayTitle(archived))
        assertFalse(repo.displayTitle(archived).contains("秘密"))
        val archiveOpen = runCatching { repo.requireOpenNote(note.uuid) }
        assertTrue(archiveOpen.isFailure)
        val unarchive = runCatching { repo.unarchive(note.uuid) }
        assertTrue(unarchive.isFailure)
        assertNotNull(repo.getNote(note.uuid)?.archivedAt)
        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
        val live = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "还没归档"))),
        )
        repo.session.lockNotebook(notebook.uuid)
        val lockedArchive = runCatching { repo.archive(live.uuid) }
        assertTrue(lockedArchive.isFailure)
        assertNull(repo.getNote(live.uuid)?.archivedAt)
        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
        repo.unarchive(note.uuid)
        assertNull(repo.getNote(note.uuid)?.archivedAt)
    }

    @Test
    fun trashSearchFindsOnlyTrashedVisibleNotes() = runBlocking {
        val live = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "还在用的季度计划"))))
        val trashed = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回收站季度计划"))))
        repo.moveToTrash(trashed.uuid)
        assertTrue(repo.search("季度").any { it.uuid == live.uuid })
        assertTrue(repo.search("季度").none { it.uuid == trashed.uuid })
        assertTrue(repo.searchTrash("季度").any { it.uuid == trashed.uuid })
        assertTrue(repo.searchTrash("季度").none { it.uuid == live.uuid })
        assertTrue(repo.searchTrash("没有这个词").isEmpty())

        val secret = repo.createNotebook("锁着")
        val hidden = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁着的回收站标题"))),
        )
        repo.encryptNotebook(secret.uuid, "secret-pass".toCharArray())
        repo.moveToTrash(hidden.uuid)
        repo.session.lockNotebook(secret.uuid)
        assertTrue(repo.searchTrash("锁着的").isEmpty())
        assertTrue(repo.trash().first().none { it.uuid == hidden.uuid })
        assertTrue(repo.unlockNotebook(secret.uuid, "secret-pass".toCharArray()))
        assertTrue(repo.searchTrash("锁着的").any { it.uuid == hidden.uuid })
    }

    @Test
    fun backupKeepsArchiveStateAndOldBackupRestoresUnarchived() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "备份归档"))))
        repo.archive(note.uuid)
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "v149.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        val decoded = BackupCodec.decode("backup-pass".toCharArray(), dest.readBytes()).first
        assertNotNull(decoded.notes.first { it.uuid == note.uuid }.archivedAt)

        val oldPayload = BackupPayload(
            notes = listOf(
                BackupNote("n1", "标题", "{}", null, 1, 2, null, null, "sand", 2, 0, false, 1, "dev"),
            ),
            notebooks = emptyList(),
            attachments = emptyList(),
            reminders = emptyList(),
            countdowns = emptyList(),
        )
        val blob = BackupCodec.encode("backup-pass".toCharArray(), oldPayload, emptyMap())
        val old = BackupCodec.decode("backup-pass".toCharArray(), blob).first
        assertNull(old.notes.single().archivedAt)
        assertNull(old.notes.single().favoritedAt)
    }

    @Test
    fun editorLineSpacingPersistsAndWorksWithTextSize() = runBlocking {
        assertEquals(EditorLineSpacing.STANDARD, settings.current().editorLineSpacing)
        settings.setEditorLineSpacing(EditorLineSpacing.LOOSE)
        settings.setEditorTextSize(EditorTextSize.LARGE)
        assertEquals(EditorLineSpacing.LOOSE, settings.current().editorLineSpacing)
        assertEquals(EditorTextSize.LARGE, settings.current().editorTextSize)
        settings.setEditorLineSpacing(EditorLineSpacing.COMPACT)
        assertEquals(EditorLineSpacing.COMPACT, settings.current().editorLineSpacing)
        settings.setEditorLineSpacing("huge")
        assertEquals(EditorLineSpacing.STANDARD, settings.current().editorLineSpacing)
    }

    @Test
    fun existingNotesStayUnarchivedAndTrashStillDeletes() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原来的笔记"))))
        assertNull(repo.getNote(note.uuid)?.archivedAt)
        repo.archive(note.uuid)
        repo.moveToTrash(note.uuid)
        val trashed = repo.getNote(note.uuid)!!
        assertNotNull(trashed.deletedAt)
        assertNotNull(trashed.archivedAt)
        assertTrue(repo.observeArchived().first().none { it.uuid == note.uuid })
        repo.restore(note.uuid)
        val restored = repo.getNote(note.uuid)!!
        assertNull(restored.deletedAt)
        assertNotNull(restored.archivedAt)
        repo.unarchive(note.uuid)
        repo.moveToTrash(note.uuid)
        repo.permanentlyDelete(note.uuid)
        assertNull(repo.getNote(note.uuid))
    }
}
