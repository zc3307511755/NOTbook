package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupCodec
import app.superbook.notes.backup.BackupNotebook
import app.superbook.notes.backup.BackupService
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version157StorageTest {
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
    fun duplicateNotebookCopiesLiveNotesWithoutTrashArchivePinFavoriteOrReminder() = runBlocking {
        val source = repo.createNotebook("日记")
        val live = repo.createNote(
            notebookUuid = source.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原标题", heading = true, bold = true))),
            paperId = "mist",
        )
        val payload = "notebook-copy".encodeToByteArray()
        val attachment = repo.addAttachment(live.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", payload)
        val withAttachment = repo.decodeDocument(repo.getNote(live.uuid)!!).let { doc ->
            NoteDocument(doc.blocks + NoteBlock.Attachment(attachmentId = attachment.uuid, kind = AttachmentKind.IMAGE))
        }
        repo.saveNote(live.uuid, withAttachment, source.uuid, "mist")
        val tag = repo.createTag("工作")
        repo.setNoteTags(live.uuid, listOf(tag.uuid))
        repo.pin(live.uuid, true)
        repo.favorite(live.uuid, true)
        repo.upsertReminder(
            ReminderEntity(
                uuid = "rem-nb",
                noteUuid = live.uuid,
                type = ReminderTypes.NOTE,
                eventAt = System.currentTimeMillis() + 60_000,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 21,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        val trashed = repo.createNote(
            notebookUuid = source.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回收站笔记"))),
        )
        repo.moveToTrash(trashed.uuid)
        val archived = repo.createNote(
            notebookUuid = source.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "归档笔记"))),
        )
        repo.archive(archived.uuid)

        val copy = repo.duplicateNotebook(source.uuid)
        assertNotEquals(source.uuid, copy.uuid)
        assertEquals("日记 副本", copy.name)
        assertEquals("日记", repo.getNotebook(source.uuid)!!.name)
        val copiedNotes = repo.notesSnapshotInNotebook(copy.uuid).filter { it.deletedAt == null && it.archivedAt == null }
        assertEquals(1, copiedNotes.size)
        val copied = copiedNotes.single()
        assertNotEquals(live.uuid, copied.uuid)
        assertEquals("原标题", repo.displayTitle(copied))
        assertEquals("mist", copied.paperId)
        assertNull(copied.pinnedAt)
        assertNull(copied.favoritedAt)
        assertNull(copied.archivedAt)
        assertNull(repo.reminderFor(copied.uuid))
        assertEquals(listOf("工作"), repo.tagsForNote(copied.uuid).map { it.name })
        val copiedDoc = repo.decodeDocument(copied)
        assertTrue((copiedDoc.blocks[0] as NoteBlock.Paragraph).heading)
        assertTrue((copiedDoc.blocks[0] as NoteBlock.Paragraph).bold)
        val copiedAtt = repo.attachmentsFor(copied.uuid).single()
        assertNotEquals(attachment.uuid, copiedAtt.uuid)
        assertArrayEquals(payload, files.readBytes(copiedAtt.relativePath, null))
        assertArrayEquals(payload, files.readBytes(attachment.relativePath, null))
        assertEquals("原标题", repo.displayTitle(repo.getNote(live.uuid)!!))
        assertNotNull(repo.getNote(live.uuid)!!.pinnedAt)
        assertNotNull(repo.reminderFor(live.uuid))
        assertNotNull(repo.getNote(trashed.uuid)!!.deletedAt)
        assertNotNull(repo.getNote(archived.uuid)!!.archivedAt)
    }

    @Test
    fun lockedNotebookCannotBeDuplicatedUntilUnlocked() = runBlocking {
        val notebook = repo.createNotebook("锁住的本")
        repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密"))),
        )
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        val refused = runCatching { repo.duplicateNotebook(notebook.uuid) }
        assertTrue(refused.isFailure)
        assertTrue(refused.exceptionOrNull()?.message.orEmpty().contains("解锁"))
        assertEquals(1, repo.allNotebooks().count { it.deletedAt == null && it.name.startsWith("锁住的本") })
        repo.setNotebookColor(notebook.uuid, "teal")
        assertEquals("teal", repo.getNotebook(notebook.uuid)!!.color)
        assertEquals("锁住的本", repo.getNotebook(notebook.uuid)!!.name)
    }

    @Test
    fun notebookColorPersistsAndOldBackupRestoresUncolored() = runBlocking {
        val notebook = repo.createNotebook("工作")
        assertNull(repo.getNotebook(notebook.uuid)!!.color)
        repo.setNotebookColor(notebook.uuid, "blue")
        assertEquals("blue", repo.getNotebook(notebook.uuid)!!.color)
        repo.renameNotebook(notebook.uuid, "工作事项")
        assertEquals("blue", repo.getNotebook(notebook.uuid)!!.color)

        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "v157-color.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        val decoded = BackupCodec.decode("backup-pass".toCharArray(), dest.readBytes()).first
        assertEquals("blue", decoded.notebooks.first { it.uuid == notebook.uuid }.color)

        val restoredDb = AppDatabase.inMemory(context)
        val restoredRepo = NotesRepository(restoredDb, files, settings, UnlockSession())
        BackupService(
            restoredRepo,
            files,
            { restoredDb.restoreTxns().upsert(it) },
            { restoredDb.restoreTxns().get(it) },
        ).restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            emptyMap(),
            defaultChoice = ConflictChoice.OVERWRITE,
        )
        assertEquals("blue", restoredRepo.getNotebook(notebook.uuid)!!.color)
        restoredDb.close()

        val oldPayload = decoded.copy(
            notebooks = decoded.notebooks.map {
                BackupNotebook(
                    uuid = it.uuid,
                    name = it.name,
                    sortOrder = it.sortOrder,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    deletedAt = it.deletedAt,
                    encrypted = it.encrypted,
                    kdfSaltB64 = it.kdfSaltB64,
                    wrappedDekB64 = it.wrappedDekB64,
                    kdfIterations = it.kdfIterations,
                    revision = it.revision,
                    recoverySaltB64 = it.recoverySaltB64,
                    recoveryWrappedDekB64 = it.recoveryWrappedDekB64,
                    recoveryKdfIterations = it.recoveryKdfIterations,
                    pinnedAt = it.pinnedAt,
                )
            },
        )
        val oldBlob = BackupCodec.encode("backup-pass".toCharArray(), oldPayload, emptyMap())
        val oldDecoded = BackupCodec.decode("backup-pass".toCharArray(), oldBlob).first
        assertTrue(oldDecoded.notebooks.all { it.color == null })
        val oldDb = AppDatabase.inMemory(context)
        val oldRepo = NotesRepository(oldDb, files, settings, UnlockSession())
        BackupService(
            oldRepo,
            files,
            { oldDb.restoreTxns().upsert(it) },
            { oldDb.restoreTxns().get(it) },
        ).restore(
            "backup-pass".toCharArray(),
            oldBlob,
            emptyMap(),
            defaultChoice = ConflictChoice.OVERWRITE,
        )
        assertNull(oldRepo.getNotebook(notebook.uuid)!!.color)
        oldDb.close()
    }
}
