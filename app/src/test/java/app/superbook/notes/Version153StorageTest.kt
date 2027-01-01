package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupService
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.NoteHistory
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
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
class Version153StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var settings: SettingsStore
    private lateinit var files: AttachmentStore
    private lateinit var context: Context
    private lateinit var session: UnlockSession

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.inMemory(context)
        settings = SettingsStore(context)
        files = AttachmentStore(context)
        session = UnlockSession()
        repo = NotesRepository(db, files, settings, session)
        runBlocking { settings.clearLock() }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking { settings.clearLock() }
    }

    @Test
    fun dividerSurvivesSaveAndOldNotesOpenWithoutHistory() = runBlocking {
        val old = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "旧笔记"))))
        assertTrue(repo.listHistory(old.uuid).isEmpty())
        val note = repo.createNote(
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "上面"),
                    NoteBlock.Divider(),
                    NoteBlock.Paragraph(text = "下面"),
                ),
            ),
        )
        val opened = repo.decodeDocument(repo.getNote(note.uuid)!!)
        assertTrue(opened.hasDivider())
        assertEquals("上面", opened.blocks.first().plainText())
        repo.saveNote(
            note.uuid,
            opened.copy(blocks = opened.blocks + NoteBlock.Paragraph(text = "再写一段")),
            note.notebookUuid,
            note.paperId,
        )
        assertTrue(repo.decodeDocument(repo.getNote(note.uuid)!!).hasDivider())
        assertEquals("旧笔记", repo.decodeDocument(repo.getNote(old.uuid)!!).plainText())
    }

    @Test
    fun historyKeepsLastTenSavedVersionsAndRestoreCanBeUndoneByRestoringAgain() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "第一版"))))
        repeat(12) { index ->
            repo.saveNote(
                note.uuid,
                NoteDocument(listOf(NoteBlock.Paragraph(text = "版本 ${index + 2}"))),
                note.notebookUuid,
                note.paperId,
            )
        }
        val history = repo.listHistory(note.uuid)
        assertEquals(NoteHistory.LIMIT, history.size)
        assertTrue(history.none { repo.previewHistory(note.uuid, it.uuid).plainText() == "版本 13" })
        val current = repo.decodeDocument(repo.getNote(note.uuid)!!)
        assertEquals("版本 13", current.plainText())
        val earlier = history.last()
        val earlierText = repo.previewHistory(note.uuid, earlier.uuid).plainText()
        repo.restoreHistory(note.uuid, earlier.uuid)
        assertEquals(earlierText, repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
        val afterRestore = repo.listHistory(note.uuid)
        val replaced = afterRestore.first { repo.previewHistory(note.uuid, it.uuid).plainText() == "版本 13" }
        repo.restoreHistory(note.uuid, replaced.uuid)
        assertEquals("版本 13", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }

    @Test
    fun lockedNotesHideHistoryAndTrashKeepsItUntilPermanentDelete() = runBlocking {
        val notebook = repo.createNotebook("锁着")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密第一版"))),
        )
        repo.saveNote(
            note.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密第二版"))),
            notebook.uuid,
            note.paperId,
        )
        assertTrue(repo.listHistory(note.uuid).isNotEmpty())
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val listed = runCatching { repo.listHistory(note.uuid) }
        assertTrue(listed.isFailure)
        assertEquals(NoteHistory.LOCKED, listed.exceptionOrNull()?.message)
        assertTrue(repo.search("秘密").isEmpty())
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(note.uuid)!!))
        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.listHistory(note.uuid)
        assertTrue(unlocked.isNotEmpty())
        assertTrue(repo.previewHistory(note.uuid, unlocked.first().uuid).plainText().contains("秘密"))

        val trash = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回收站第一版"))))
        repo.saveNote(
            trash.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "回收站第二版"))),
            trash.notebookUuid,
            trash.paperId,
        )
        repo.moveToTrash(trash.uuid)
        assertTrue(repo.allHistory().any { it.noteUuid == trash.uuid })
        repo.restore(trash.uuid)
        assertTrue(repo.listHistory(trash.uuid).isNotEmpty())
        repo.moveToTrash(trash.uuid)
        repo.permanentlyDelete(trash.uuid)
        assertTrue(repo.allHistory().none { it.noteUuid == trash.uuid })
        assertTrue(repo.observeTimeline().first().none { it.uuid == trash.uuid })
    }

    @Test
    fun backupKeepsHistoryAndOldBackupsRestoreWithEmptyHistory() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "备份第一版"))))
        repo.saveNote(
            note.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "备份第二版"))),
            note.notebookUuid,
            note.paperId,
        )
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "v153-history.sbk")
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
        assertEquals("备份第二版", restoredRepo.decodeDocument(restoredRepo.getNote(note.uuid)!!).plainText())
        val restoredHistory = restoredRepo.listHistory(note.uuid)
        assertTrue(restoredHistory.isNotEmpty())
        assertTrue(restoredRepo.previewHistory(note.uuid, restoredHistory.first().uuid).plainText().contains("备份第一版"))
        restoredDb.close()

        val emptyHistoryNote = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "没有历史的旧备份"))))
        assertTrue(repo.listHistory(emptyHistoryNote.uuid).isEmpty())
        assertFalse(repo.decodeDocument(repo.getNote(emptyHistoryNote.uuid)!!).plainText().isBlank())
    }
}
