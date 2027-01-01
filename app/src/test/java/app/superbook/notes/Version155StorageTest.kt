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
import app.superbook.notes.domain.AllNotesMarkdownImport
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.export.MarkdownZipImporter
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version155StorageTest {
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
    fun zipImportCreatesNotesAndNotebooksWithoutOverwriting() = runBlocking {
        val existing = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原来的笔记"))))
        val diary = repo.createNotebook("日记")
        val zip = File(files.exportDir, "import-ok.zip")
        writeZip(
            zip,
            mapOf(
                "日记/计划.md" to "# 计划\n\n写日记",
                "新本/灵感.markdown" to "一条灵感",
                "未分类/随手.md" to "随手记",
                "readme.txt" to "不是 markdown",
            ),
        )
        val result = MarkdownZipImporter.importZip(repo, settings, session, zip)
        assertEquals(3, result.imported)
        assertEquals(1, result.skipped)
        assertEquals(0, result.redirectedLocked)
        assertEquals(1, result.createdNotebooks)
        assertEquals("原来的笔记", repo.decodeDocument(repo.getNote(existing.uuid)!!).plainText())
        val live = repo.allNotes().filter { it.deletedAt == null }
        assertEquals(4, live.size)
        val importedDiary = live.first { repo.decodeDocument(it).plainText().contains("写日记") }
        assertEquals(diary.uuid, importedDiary.notebookUuid)
        val created = repo.notebooks().first().first { it.name == "新本" }
        val importedNew = live.first { repo.decodeDocument(it).plainText().contains("一条灵感") }
        assertEquals(created.uuid, importedNew.notebookUuid)
        val uncategorized = live.first { repo.decodeDocument(it).plainText().contains("随手记") }
        assertNull(uncategorized.notebookUuid)
        assertTrue(AllNotesMarkdownImport.resultMessage(result).contains("跳过了 1"))
    }

    @Test
    fun zipImportSendsLockedNotebookNotesToUncategorizedAndLeavesInvalidZipUntouched() = runBlocking {
        val lockedBook = repo.createNotebook("锁本")
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)
        val before = repo.allNotes().size
        val zip = File(files.exportDir, "import-locked.zip")
        writeZip(zip, mapOf("锁本/秘密.md" to "不该进锁本"))
        val result = MarkdownZipImporter.importZip(repo, settings, session, zip)
        assertEquals(1, result.imported)
        assertEquals(1, result.redirectedLocked)
        val imported = repo.allNotes().first { it.notebookUuid == null && it.deletedAt == null }
        assertTrue(repo.decodeDocument(imported).plainText().contains("不该进锁本"))
        assertTrue(AllNotesMarkdownImport.resultMessage(result).contains("未分类"))

        val broken = File(files.exportDir, "broken.zip")
        broken.writeText("this is not a zip")
        val failed = runCatching { MarkdownZipImporter.importZip(repo, settings, session, broken) }
        assertTrue(failed.isFailure)
        assertEquals(AllNotesMarkdownImport.UNREADABLE_ZIP, failed.exceptionOrNull()?.message)
        assertEquals(before + 1, repo.allNotes().size)
    }

    @Test
    fun zipImportRequiresUnlockWhenAppLockIsOn() = runBlocking {
        settings.saveLock("c2FsdA==", "aGFzaA==")
        session.lockApp()
        val zip = File(files.exportDir, "import-locked-app.zip")
        writeZip(zip, mapOf("一篇.md" to "锁屏时不能导入"))
        val failed = runCatching { MarkdownZipImporter.importZip(repo, settings, session, zip) }
        assertTrue(failed.isFailure)
        assertEquals(AllNotesMarkdownImport.LOCKED_APP, failed.exceptionOrNull()?.message)
        assertTrue(repo.allNotes().isEmpty())
        session.unlockApp()
        val imported = MarkdownZipImporter.importZip(repo, settings, session, zip)
        assertEquals(1, imported.imported)
    }

    @Test
    fun batchFavoriteTogglesAndSkipsLockedNotes() = runBlocking {
        val first = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "甲"))))
        val second = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "乙"))))
        val lockedBook = repo.createNotebook("锁收藏")
        val locked = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密"))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val favorited = repo.favoriteMany(listOf(first.uuid, second.uuid, locked.uuid))
        assertTrue(favorited.favorited)
        assertEquals(2, favorited.changedCount)
        assertEquals(1, favorited.skippedLocked)
        assertNotNull(repo.getNote(first.uuid)!!.favoritedAt)
        assertNotNull(repo.getNote(second.uuid)!!.favoritedAt)
        assertNull(repo.getNote(locked.uuid)!!.favoritedAt)

        val cleared = repo.favoriteMany(listOf(first.uuid, second.uuid, locked.uuid))
        assertFalse(cleared.favorited)
        assertNull(repo.getNote(first.uuid)!!.favoritedAt)
        assertNull(repo.getNote(second.uuid)!!.favoritedAt)
    }

    @Test
    fun batchTagAddsOneTagAndSkipsLockedNotes() = runBlocking {
        val first = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "甲"))))
        val second = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "乙"))))
        val lockedBook = repo.createNotebook("锁标签")
        val locked = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密"))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val tagged = repo.tagMany(listOf(first.uuid, second.uuid, locked.uuid), "工作")
        assertEquals(2, tagged.taggedCount)
        assertEquals(1, tagged.skippedLocked)
        assertEquals("工作", tagged.tagName)
        assertTrue(repo.tagsForNote(first.uuid).any { it.name == "工作" })
        assertTrue(repo.tagsForNote(second.uuid).any { it.name == "工作" })
        assertTrue(repo.allNoteTags().none { it.noteUuid == locked.uuid })
    }

    @Test
    fun pinnedNotebooksStayAboveAndBackupKeepsPin() = runBlocking {
        val first = repo.createNotebook("甲")
        val second = repo.createNotebook("乙")
        val third = repo.createNotebook("丙")
        assertNull(repo.getNotebook(first.uuid)!!.pinnedAt)
        repo.pinNotebook(third.uuid, true)
        assertEquals(listOf(third.uuid, first.uuid, second.uuid), repo.notebooks().first().map { it.uuid })
        repo.moveNotebook(second.uuid, -1)
        assertEquals(listOf(third.uuid, second.uuid, first.uuid), repo.notebooks().first().map { it.uuid })
        repo.moveNotebook(third.uuid, 1)
        assertEquals(listOf(third.uuid, second.uuid, first.uuid), repo.notebooks().first().map { it.uuid })

        val locked = repo.createNotebook("锁住的本")
        val note = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标题"))),
        )
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        repo.pinNotebook(locked.uuid, true)
        val listed = repo.notebooks().first()
        assertTrue(listed.takeWhile { it.pinnedAt != null }.any { it.uuid == locked.uuid })
        assertEquals("锁住的本", listed.first { it.uuid == locked.uuid }.name)
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(note.uuid)!!))
        assertFalse(repo.displayTitle(repo.getNote(note.uuid)!!).contains("秘密"))

        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "v155-pin.sbk")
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
        assertNotNull(restoredRepo.getNotebook(third.uuid)!!.pinnedAt)
        assertNotNull(restoredRepo.getNotebook(locked.uuid)!!.pinnedAt)
        assertNull(restoredRepo.getNotebook(first.uuid)!!.pinnedAt)
        restoredDb.close()
    }

    private fun writeZip(target: File, files: Map<String, String>) {
        target.parentFile?.mkdirs()
        ZipOutputStream(target.outputStream()).use { zip ->
            files.forEach { (name, body) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.encodeToByteArray())
                zip.closeEntry()
            }
        }
    }
}
