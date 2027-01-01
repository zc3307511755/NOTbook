package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupService
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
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
        assertTrue(repo.search("%").isEmpty())
        assertTrue(repo.search("季_计划").isEmpty())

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

    @Test
    fun encryptedImportCopyDoesNotShareAttachmentFiles() = runBlocking {
        val secret = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原文"))),
        )
        val att = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "hello-image".encodeToByteArray())
        val doc = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "原文"),
                NoteBlock.Attachment(attachmentId = att.uuid, kind = AttachmentKind.IMAGE),
            ),
        )
        repo.saveNote(note.uuid, doc, secret.uuid, "sand")
        repo.encryptNotebook(secret.uuid, "pw-secret".toCharArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "copy-test.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.IMPORT_COPY),
        )
        val copy = repo.allNotes().single { it.uuid != note.uuid }
        val copyAtt = repo.attachmentsFor(copy.uuid).single()
        val origAtt = repo.attachmentsFor(note.uuid).single()
        assertNotEquals(origAtt.uuid, copyAtt.uuid)
        assertNotEquals(origAtt.relativePath, copyAtt.relativePath)
        assertTrue(files.fileFor(origAtt.relativePath).exists())
        assertTrue(files.fileFor(copyAtt.relativePath).exists())
        assertEquals(listOf(copyAtt.uuid), repo.decodeDocument(copy).attachmentIds())

        repo.permanentlyDelete(copy.uuid)
        repo.session.lockNotebook(secret.uuid)
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.IMPORT_COPY),
            notebookPasswords = mapOf(secret.uuid to "pw-secret".toCharArray()),
        )
        val copyAgain = repo.allNotes().single { it.uuid != note.uuid }
        assertTrue(repo.unlockNotebook(secret.uuid, "pw-secret".toCharArray()))
        val againAtt = repo.attachmentsFor(copyAgain.uuid).single()
        assertNotEquals(origAtt.relativePath, againAtt.relativePath)
        assertEquals(listOf(againAtt.uuid), repo.decodeDocument(copyAgain).attachmentIds())
        assertTrue(files.fileFor(origAtt.relativePath).exists())
    }

    @Test
    fun overwriteRemovesAttachmentsMissingFromBackup() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "备份"))))
        val kept = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "keep".encodeToByteArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "overwrite-att.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        val extra = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "extra".encodeToByteArray())
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "本地后来加了图"))), null, "sand")
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.OVERWRITE),
        )
        val ids = repo.attachmentsFor(note.uuid).map { it.uuid }
        assertEquals(listOf(kept.uuid), ids)
        assertTrue(!files.fileFor(extra.relativePath).exists())
    }

    @Test
    fun restoringNotebookRestoresItsNotesTogether() = runBlocking {
        val notebook = repo.createNotebook("旧本")
        val first = repo.createNote(notebookUuid = notebook.uuid, document = NoteDocument(listOf(NoteBlock.Paragraph(text = "一"))))
        val second = repo.createNote(notebookUuid = notebook.uuid, document = NoteDocument(listOf(NoteBlock.Paragraph(text = "二"))))
        repo.deleteNotebook(notebook.uuid)
        assertTrue(repo.trashNotebooks().first().any { it.uuid == notebook.uuid })
        repo.restoreNotebook(notebook.uuid)
        assertTrue(repo.notebooks().first().any { it.uuid == notebook.uuid })
        assertEquals(null, repo.getNote(first.uuid)!!.deletedAt)
        assertEquals(null, repo.getNote(second.uuid)!!.deletedAt)
    }

    @Test
    fun wrongPasswordRestoreDoesNotChangeLocalNotes() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "本地"))))
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "wrong-pass.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "后来改的"))), null, "sand")
        try {
            backup.restore("wrong-pass".toCharArray(), dest.readBytes(), mapOf(note.uuid to ConflictChoice.OVERWRITE))
            fail("wrong password should stop restore")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("密码") || e.message!!.contains("损坏"))
        }
        assertEquals("后来改的", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }

    @Test
    fun restoringNoteAlsoRestoresDeletedNotebook() = runBlocking {
        val notebook = repo.createNotebook("旧本")
        val note = repo.createNote(notebookUuid = notebook.uuid, document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回来"))))
        repo.deleteNotebook(notebook.uuid)
        assertTrue(repo.notebooks().first().none { it.uuid == notebook.uuid })
        repo.restore(note.uuid)
        assertTrue(repo.notebooks().first().any { it.uuid == notebook.uuid })
        assertEquals(null, repo.getNote(note.uuid)!!.deletedAt)
    }

    @Test
    fun keepLocalRestoreDoesNotReplaceReminderOrNewerCountdown() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "备份"))))
        repo.upsertReminder(
            ReminderEntity("rem-backup", note.uuid, ReminderTypes.NOTE, 2_000L, 0, "NONE", true, 3101, 1L),
        )
        repo.upsertCountdown(
            CountdownEntity("cd-1", "备份日子", 5_000L, true, false, null, 1L, 1L, false),
        )
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "reminder-keep.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.deleteReminder("rem-backup")
        repo.upsertReminder(
            ReminderEntity("rem-local", note.uuid, ReminderTypes.NOTE, 9_000L, 0, "NONE", true, 3102, 2L),
        )
        repo.upsertCountdown(
            CountdownEntity("cd-1", "本地日子", 8_000L, true, false, null, 1L, 9L, false),
        )
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.KEEP_LOCAL),
        )
        assertEquals(9_000L, repo.reminderFor(note.uuid)!!.eventAt)
        assertEquals("本地日子", repo.getCountdown("cd-1")!!.title)
    }

    @Test
    fun pruneKeepsAttachmentUntilItIsUnused() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "图"))))
        val att = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "pic".encodeToByteArray())
        repo.pruneUnusedAttachments(note.uuid, setOf(att.uuid))
        assertEquals(1, repo.attachmentsFor(note.uuid).size)
        repo.pruneUnusedAttachments(note.uuid, emptySet())
        assertTrue(repo.attachmentsFor(note.uuid).isEmpty())
        assertTrue(!files.fileFor(att.relativePath).exists())
    }

    @Test
    fun encryptingLockedNotebookDoesNotWipeNotes() = runBlocking {
        val notebook = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "不能被清空"))),
        )
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        val before = repo.getNote(note.uuid)!!.bodyJson
        repo.session.lockNotebook(notebook.uuid)
        try {
            repo.encryptNotebook(notebook.uuid, "another-pass".toCharArray())
            fail("already encrypted notebook should be refused")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("加密"))
        }
        assertEquals(before, repo.getNote(note.uuid)!!.bodyJson)
        assertTrue(repo.unlockNotebook(notebook.uuid, "secret-pass".toCharArray()))
        assertEquals("不能被清空", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }

    @Test
    fun backupStopsWhenAttachmentFileIsMissing() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "有附件"))))
        val att = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "pic".encodeToByteArray())
        files.delete(att.relativePath)
        val backup = BackupService(repo, files, {}, { null })
        try {
            backup.createBackup("backup-pass".toCharArray(), File(files.backupDir, "missing.sbk"))
            fail("missing attachment should stop backup")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("附件"))
        }
    }

    @Test
    fun restoreWithoutChoiceKeepsLocalNote() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "备份里的"))))
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "keep-local.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "本地后来改的"))), null, "sand")
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), emptyMap())
        val text = repo.decodeDocument(repo.getNote(note.uuid)!!).plainText()
        assertEquals("本地后来改的", text)
    }

    @Test
    fun trashKeepsReminderUntilPermanentDelete() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "记得买菜"))))
        val reminder = ReminderEntity(
            uuid = "rem-1",
            noteUuid = note.uuid,
            type = ReminderTypes.NOTE,
            eventAt = System.currentTimeMillis() + 3_600_000,
            leadTimeMinutes = 5,
            repeatRule = "NONE",
            enabled = true,
            requestCode = 4242,
            updatedAt = System.currentTimeMillis(),
        )
        repo.upsertReminder(reminder)
        assertEquals(4242, repo.moveToTrash(note.uuid))
        val paused = repo.reminderFor(note.uuid)
        assertNotNull(paused)
        assertTrue(paused!!.enabled)
        val revived = repo.restore(note.uuid)
        assertNotNull(revived)
        assertTrue(revived!!.enabled)
        assertEquals(note.uuid, revived.noteUuid)
        repo.upsertReminder(reminder.copy(enabled = false, updatedAt = System.currentTimeMillis()))
        repo.moveToTrash(note.uuid)
        assertEquals(null, repo.restore(note.uuid))
        assertFalse(repo.reminderFor(note.uuid)!!.enabled)
        repo.permanentlyDelete(note.uuid)
        assertEquals(null, repo.reminderFor(note.uuid))
    }

    @Test
    fun lockingAppHidesEncryptedNotebookKeys() = runBlocking {
        val secret = repo.createNotebook("私密")
        repo.encryptNotebook(secret.uuid, "pw-secret".toCharArray())
        assertTrue(repo.session.isNotebookUnlocked(secret.uuid))
        repo.session.lockApp()
        assertFalse(repo.session.isNotebookUnlocked(secret.uuid))
        assertFalse(repo.session.appUnlocked)
    }

    @Test
    fun restoreKeepsEncryptedNoteWhenNotebookKeyChanged() = runBlocking {
        val secret = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "旧密钥"))),
        )
        repo.encryptNotebook(secret.uuid, "old-pass".toCharArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "rekey.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        assertTrue(repo.removeNotebookEncryption(secret.uuid, "old-pass".toCharArray()))
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "新内容"))), secret.uuid, "sand")
        repo.encryptNotebook(secret.uuid, "new-pass".toCharArray())
        val before = repo.getNote(note.uuid)!!.bodyJson
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.OVERWRITE),
        )
        assertEquals(before, repo.getNote(note.uuid)!!.bodyJson)
        assertEquals("新内容", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }

    @Test
    fun skippedEncryptedOverwriteKeepsLocalAttachments() = runBlocking {
        val secret = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "旧"))),
        )
        repo.encryptNotebook(secret.uuid, "old-pass".toCharArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "rekey-att.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        assertTrue(repo.removeNotebookEncryption(secret.uuid, "old-pass".toCharArray()))
        val extra = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "local-image".encodeToByteArray())
        repo.saveNote(
            note.uuid,
            NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "新"),
                    NoteBlock.Attachment(attachmentId = extra.uuid, kind = AttachmentKind.IMAGE),
                ),
            ),
            secret.uuid,
            "sand",
        )
        repo.encryptNotebook(secret.uuid, "new-pass".toCharArray())
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.OVERWRITE),
        )
        assertEquals(listOf(extra.uuid), repo.attachmentsFor(note.uuid).map { it.uuid })
        assertTrue(files.fileFor(repo.attachmentsFor(note.uuid).single().relativePath).exists())
    }

    @Test
    fun countdownBackgroundSurvivesBackupAndIsRemovedOnDelete() = runBlocking {
        val photo = File(files.countdownBg, "src.jpg").apply { writeBytes("countdown-photo".encodeToByteArray()) }
        repo.upsertCountdown(
            CountdownEntity("cd-bg", "纪念日", 5_000L, true, false, photo.absolutePath, 1L, 1L, false),
        )
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "countdown-bg.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        photo.delete()
        repo.deleteCountdown("cd-bg")
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), emptyMap())
        val restored = repo.getCountdown("cd-bg")!!
        assertTrue(File(restored.backgroundPath!!).exists())
        assertEquals("countdown-photo", File(restored.backgroundPath!!).readText())
        repo.deleteCountdown("cd-bg")
        assertTrue(!File(restored.backgroundPath!!).exists())
    }

    @Test
    fun customSignatureSurvivesBackup() = runBlocking {
        val signature = File(files.signatures, "custom.png").apply { writeBytes("sig-bytes".encodeToByteArray()) }
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "signature.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        signature.delete()
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), emptyMap())
        assertEquals("sig-bytes", File(files.signatures, "custom.png").readText())
    }

    @Test
    fun restoreDoesNotReplaceNotebookKeyWhenBackupNotebookIsNewer() = runBlocking {
        val secret = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "本地"))),
        )
        repo.encryptNotebook(secret.uuid, "old-pass".toCharArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "newer-notebook.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        assertTrue(repo.removeNotebookEncryption(secret.uuid, "old-pass".toCharArray()))
        repo.encryptNotebook(secret.uuid, "new-pass".toCharArray())
        val localNotebook = repo.getNotebook(secret.uuid)!!
        repo.renameNotebook(secret.uuid, "私密改名")
        val renamed = repo.getNotebook(secret.uuid)!!
        repo.upsertNotebookEntity(renamed.copy(updatedAt = 1L))
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), mapOf(note.uuid to ConflictChoice.KEEP_LOCAL))
        val after = repo.getNotebook(secret.uuid)!!
        assertTrue(localNotebook.wrappedDek!!.contentEquals(after.wrappedDek!!))
        assertEquals("本地", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }

    @Test
    fun attachmentPathCannotEscapeStore() {
        try {
            files.fileFor("../secret")
            fail("escaping path should be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("路径"))
        }
    }

    @Test
    fun trashedBackupDoesNotHideLiveNote() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "还在"))))
        repo.moveToTrash(note.uuid)
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "trashed.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.restore(note.uuid)
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "本地还在"))), null, "sand")
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.OVERWRITE),
        )
        assertEquals(null, repo.getNote(note.uuid)!!.deletedAt)
        assertEquals("本地还在", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }

    @Test
    fun saveRejectsTrashedNote() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原文"))))
        repo.moveToTrash(note.uuid)
        try {
            repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "覆盖"))), null, "sand")
            fail("trashed note should reject save")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("回收站"))
        }
    }

    @Test
    fun pinRejectsTrashedAndLockedNotes() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "置顶"))))
        repo.moveToTrash(note.uuid)
        try {
            repo.pin(note.uuid, true)
            fail("trashed note should reject pin")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("回收站"))
        }
        assertEquals(null, repo.getNote(note.uuid)!!.pinnedAt)

        repo.restore(note.uuid)
        val secret = repo.createNotebook("私密")
        val locked = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁"))),
        )
        repo.encryptNotebook(secret.uuid, "pw-secret".toCharArray())
        repo.session.lockNotebook(secret.uuid)
        try {
            repo.pin(locked.uuid, true)
            fail("locked notebook should reject pin")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("解锁"))
        }
        assertEquals(null, repo.getNote(locked.uuid)!!.pinnedAt)
    }

    @Test
    fun shareGuardRejectsTrashedAndLockedNotes() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "分享"))))
        repo.moveToTrash(note.uuid)
        try {
            repo.requireOpenNote(note.uuid)
            fail("trashed note should reject share")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("回收站"))
        }

        repo.restore(note.uuid)
        val secret = repo.createNotebook("私密")
        val locked = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁"))),
        )
        repo.encryptNotebook(secret.uuid, "pw-secret".toCharArray())
        repo.session.lockNotebook(secret.uuid)
        try {
            repo.requireOpenNote(locked.uuid)
            fail("locked notebook should reject share")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("解锁"))
        }
    }

    @Test
    fun previewIgnoresTrashedBackupWhenLocalLive() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "还在"))))
        repo.moveToTrash(note.uuid)
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "trashed-preview.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.restore(note.uuid)
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "本地还在"))), null, "sand")
        val preview = backup.preview("backup-pass".toCharArray(), dest.readBytes(), repo.allNotes())
        assertTrue(preview.conflicts.none { it.uuid == note.uuid })
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.IMPORT_COPY),
        )
        assertEquals(null, repo.getNote(note.uuid)!!.deletedAt)
        assertEquals("本地还在", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
        assertEquals(1, repo.allNotes().count { it.uuid == note.uuid || it.title.contains("导入") })
    }

    @Test
    fun migrationWithoutChoiceKeepsExistingLocalNote() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "旧手机"))))
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "migrate.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.saveNote(note.uuid, NoteDocument(listOf(NoteBlock.Paragraph(text = "新手机后来写的"))), null, "sand")
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), emptyMap())
        assertEquals("新手机后来写的", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.OVERWRITE),
        )
        assertEquals("旧手机", repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())
    }

    @Test
    fun keepLocalRestoreDoesNotReplaceAttachments() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "图"))))
        val kept = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "keep".encodeToByteArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "keep-att.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        val extra = repo.addAttachment(note.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "local-extra".encodeToByteArray())
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), emptyMap())
        val ids = repo.attachmentsFor(note.uuid).map { it.uuid }.toSet()
        assertEquals(setOf(kept.uuid, extra.uuid), ids)
        assertTrue(files.fileFor(extra.relativePath).exists())
    }

    @Test
    fun restoreReportsSkippedEncryptedOverwrite() = runBlocking {
        val secret = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "旧密钥"))),
        )
        repo.encryptNotebook(secret.uuid, "old-pass".toCharArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "rekey-report.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        assertTrue(repo.removeNotebookEncryption(secret.uuid, "old-pass".toCharArray()))
        repo.encryptNotebook(secret.uuid, "new-pass".toCharArray())
        val result = backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.OVERWRITE),
        )
        assertEquals(1, result.skippedEncrypted)
        assertTrue(result.summarySuffix().contains("加密笔记"))
    }

    @Test
    fun keepLocalRestoreKeepsExistingSignatureAndCountdown() = runBlocking {
        val signature = File(files.signatures, "custom.png").apply { writeBytes("local-sig".encodeToByteArray()) }
        repo.upsertCountdown(CountdownEntity("cd-keep", "备份日子", 5_000L, true, false, null, 1L, 1L, false))
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "keep-aux.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        signature.writeBytes("phone-sig".encodeToByteArray())
        repo.upsertCountdown(CountdownEntity("cd-keep", "本机日子", 8_000L, true, false, null, 1L, 9L, false))
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            emptyMap(),
            preserveExistingAuxiliary = true,
        )
        assertEquals("phone-sig", File(files.signatures, "custom.png").readText())
        assertEquals("本机日子", repo.getCountdown("cd-keep")!!.title)
    }

    @Test
    fun noteBackgroundSurvivesBackupAndKeepLocal() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "背景"))))
        repo.setNoteBackground(note.uuid, "photo-bg".encodeToByteArray())
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "note-bg.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.setNoteBackground(note.uuid, "local-bg".encodeToByteArray())
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), emptyMap())
        val kept = repo.getNote(note.uuid)!!
        assertEquals("local-bg", File(kept.backgroundPath!!).readText())
        backup.restore(
            "backup-pass".toCharArray(),
            dest.readBytes(),
            mapOf(note.uuid to ConflictChoice.OVERWRITE),
        )
        val overwritten = repo.getNote(note.uuid)!!
        assertEquals("photo-bg", File(overwritten.backgroundPath!!).readText())
    }

    @Test
    fun restoreDoesNotWriteBackupAttachmentIntoAnotherNoteFolder() = runBlocking {
        val kept = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "留下"))))
        val keptAtt = repo.addAttachment(kept.uuid, AttachmentKind.IMAGE, "jpg", "image/jpeg", "local-secret".encodeToByteArray())
        val incoming = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "外来"))))
        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "path-safe.sbk")
        backup.createBackup("backup-pass".toCharArray(), dest)
        repo.permanentlyDelete(incoming.uuid)
        backup.restore("backup-pass".toCharArray(), dest.readBytes(), emptyMap())
        assertEquals("local-secret", files.fileFor(keptAtt.relativePath).readText())
        assertTrue(repo.getNote(incoming.uuid) != null)
    }

    @Test
    fun migrationExportDeletesTemporaryPayload() = runBlocking {
        repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "迁移"))))
        val backup = BackupService(repo, files, {}, { null })
        val blob = backup.exportPlainPayloadForMigration("backup-pass".toCharArray())
        assertTrue(blob.isNotEmpty())
        assertTrue(!File(files.migrationDir, "payload.sbk").exists())
    }

    @Test
    fun changingPaperKeepsGalleryBackground() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "纸张"))))
        val withPhoto = repo.setNoteBackground(note.uuid, "keep-photo".encodeToByteArray())
        val path = withPhoto.backgroundPath!!
        val updated = repo.setNotePaper(note.uuid, "rose")
        assertEquals("rose", updated.paperId)
        assertEquals(path, updated.backgroundPath)
        assertEquals("keep-photo", File(updated.backgroundPath!!).readText())
    }

    @Test
    fun rewritingNoteBackgroundKeepsReadableFile() = runBlocking {
        val note = repo.createNote()
        repo.setNoteBackground(note.uuid, "first-bg".encodeToByteArray())
        val rewritten = repo.setNoteBackground(note.uuid, "second-bg".encodeToByteArray())
        assertEquals("second-bg", File(rewritten.backgroundPath!!).readText())
        assertTrue(!File(files.noteBackgrounds, "${note.uuid}.jpg.tmp").exists())
    }
}
