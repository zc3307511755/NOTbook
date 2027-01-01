package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.backup.BackupService
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.SearchFilters
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
@Config(sdk = [34])
class Version140StorageTest {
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
    fun tagsFavoritesTemplatesAndBackupStayCompatible() = runBlocking {
        repo.seedIfNeeded()
        repo.seedTemplatesIfNeeded()
        assertEquals(8, repo.allTemplates().size)
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "带标签的笔记"))))
        val tag = repo.addTagToNote(note.uuid, " 工作 ")
        repo.addTagToNote(note.uuid, "工作")
        assertEquals(1, repo.allTags().size)
        repo.favorite(note.uuid, true)
        repo.pin(note.uuid, true)
        assertEquals(1, repo.search("", SearchFilters(tagUuids = setOf(tag.uuid), favoriteOnly = true)).size)
        repo.moveToTrash(note.uuid)
        assertNotNull(repo.getNote(note.uuid)?.favoritedAt)
        repo.restore(note.uuid)
        assertNotNull(repo.getNote(note.uuid)?.favoritedAt)
        repo.deleteTag(tag.uuid)
        assertNotNull(repo.getNote(note.uuid))
        assertTrue(repo.tagsForNote(note.uuid).isEmpty())

        val templated = repo.createNote(templateUuid = "builtin-diary")
        assertTrue(repo.decodeDocument(templated).plainText().contains("日记"))

        val backup = BackupService(repo, files, {}, { null })
        val dest = File(files.backupDir, "v140.sbk")
        repo.addTagToNote(note.uuid, "备份标签")
        backup.createBackup("backup-pass".toCharArray(), dest)
        val decoded = app.superbook.notes.backup.BackupCodec.decode("backup-pass".toCharArray(), dest.readBytes()).first
        assertTrue(decoded.tags.any { it.name == "备份标签" })
        assertTrue(decoded.templates.isNotEmpty())
        assertNotNull(decoded.notes.first { it.uuid == note.uuid }.favoritedAt)
    }

    @Test
    fun lockedNotebookHidesCalendarTitlesAndTagNames() = runBlocking {
        val secret = repo.createNotebook("私密")
        val note = repo.createNote(
            notebookUuid = secret.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标题"))),
        )
        repo.addTagToNote(note.uuid, "秘密标签")
        repo.encryptNotebook(secret.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(secret.uuid)
        val cal = Calendar.getInstance()
        val dayNotes = repo.notesOnCalendarDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            CalendarTimeMode.UPDATED,
        )
        assertTrue(dayNotes.none { it.uuid == note.uuid })
        assertTrue(repo.visibleTags().none { it.name == "秘密标签" })
        assertTrue(repo.search("秘密").isEmpty())
        assertTrue(repo.observeFavorites().first().none { it.uuid == note.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(note.uuid)!!))
    }

    @Test
    fun oldBackupWithoutNewFieldsStillDecodes() {
        val payload = app.superbook.notes.backup.BackupPayload(
            notes = listOf(
                app.superbook.notes.backup.BackupNote("n1", "标题", "{}", null, 1, 2, null, null, "sand", 2, 0, false, 1, "dev"),
            ),
            notebooks = emptyList(),
            attachments = emptyList(),
            reminders = emptyList(),
            countdowns = emptyList(),
        )
        val blob = app.superbook.notes.backup.BackupCodec.encode("backup-pass".toCharArray(), payload, emptyMap())
        val decoded = app.superbook.notes.backup.BackupCodec.decode("backup-pass".toCharArray(), blob).first
        assertEquals("标题", decoded.notes.single().title)
        assertNull(decoded.notes.single().favoritedAt)
        assertTrue(decoded.tags.isEmpty())
    }
}
