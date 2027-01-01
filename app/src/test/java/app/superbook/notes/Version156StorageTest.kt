package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupCodec
import app.superbook.notes.backup.BackupService
import app.superbook.notes.backup.BackupTag
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.UpcomingReminders
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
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
@Config(sdk = [34])
class Version156StorageTest {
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
    fun tagColorPersistsAndOldBackupRestoresUncolored() = runBlocking {
        val tag = repo.createTag("工作")
        assertNull(repo.getTag(tag.uuid)!!.color)
        repo.setTagColor(tag.uuid, "blue")
        assertEquals("blue", repo.getTag(tag.uuid)!!.color)
        repo.renameTag(tag.uuid, "工作事项")
        assertEquals("blue", repo.getTag(tag.uuid)!!.color)

        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "带颜色标签"))))
        repo.addTagToNote(note.uuid, "工作事项")
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "v156-color.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        val decoded = BackupCodec.decode("backup-pass".toCharArray(), dest.readBytes()).first
        assertEquals("blue", decoded.tags.first { it.uuid == tag.uuid }.color)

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
        assertEquals("blue", restoredRepo.getTag(tag.uuid)!!.color)
        restoredDb.close()

        val oldPayload = decoded.copy(
            tags = decoded.tags.map { BackupTag(it.uuid, it.name, it.nameKey, it.createdAt, it.updatedAt) },
        )
        val oldBlob = BackupCodec.encode("backup-pass".toCharArray(), oldPayload, emptyMap())
        val oldDecoded = BackupCodec.decode("backup-pass".toCharArray(), oldBlob).first
        assertTrue(oldDecoded.tags.all { it.color == null })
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
        assertNull(oldRepo.getTag(tag.uuid)!!.color)
        oldDb.close()
    }

    @Test
    fun upcomingListHidesLockedNoteTitleAndSkipsPastOneShot() = runBlocking {
        val open = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开提醒笔记"))))
        val lockedBook = repo.createNotebook("锁提醒")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密提醒标题"))),
        )
        val now = System.currentTimeMillis()
        repo.upsertReminder(
            app.superbook.notes.data.db.ReminderEntity(
                uuid = "open-soon",
                noteUuid = open.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 3_600_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 11,
                updatedAt = now,
            ),
        )
        repo.upsertReminder(
            app.superbook.notes.data.db.ReminderEntity(
                uuid = "open-past",
                noteUuid = open.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now - 3_600_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 12,
                updatedAt = now,
            ),
        )
        repo.upsertReminder(
            app.superbook.notes.data.db.ReminderEntity(
                uuid = "secret-soon",
                noteUuid = secret.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 7_200_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 13,
                updatedAt = now,
            ),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val items = repo.upcomingReminders(now)
        assertTrue(items.none { it.id == "open-past" })
        assertTrue(items.any { it.id == "open-soon" && it.title.contains("公开提醒") && it.canOpen })
        val hidden = items.first { it.id == "secret-soon" }
        assertEquals(UpcomingReminders.GENERIC_NOTE, hidden.title)
        assertTrue(hidden.titleHidden)
        assertFalse(hidden.canOpen)
        assertFalse(hidden.title.contains("秘密"))
    }
}
