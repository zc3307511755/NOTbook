package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.ArchiveSort
import app.superbook.notes.domain.ArchiveSortNote
import app.superbook.notes.domain.CountdownExport
import app.superbook.notes.domain.CountdownExportItem
import app.superbook.notes.domain.NoteArchive
import app.superbook.notes.domain.TrashSort
import app.superbook.notes.domain.TrashSortNote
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version165StorageTest {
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
        runBlocking {
            settings.clearLock()
            settings.setArchiveSort(ArchiveSort.DEFAULT)
            settings.setTrashSort(TrashSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setArchiveSort(ArchiveSort.DEFAULT)
            settings.setTrashSort(TrashSort.DEFAULT)
        }
    }

    @Test
    fun archiveSearchAndSortRememberChoiceAndHideLockedTitles() = runBlocking {
        assertEquals(ArchiveSort.DEFAULT, settings.current().archiveSort)
        settings.setArchiveSort(ArchiveSort.TITLE)
        assertEquals(ArchiveSort.TITLE, settings.current().archiveSort)
        settings.setArchiveSort("nope")
        assertEquals(ArchiveSort.DEFAULT, settings.current().archiveSort)

        val diary = repo.createNotebook("日记")
        val older = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Zebra 归档牛奶"))),
        )
        val newer = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Apple 归档日记"))),
        )
        repo.archive(older.uuid)
        repo.archive(newer.uuid)

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密归档牛奶"))),
        )
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        assertTrue(runCatching { repo.archive(secret.uuid) }.isFailure)
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.archive(secret.uuid)
        repo.session.lockNotebook(locked.uuid)

        assertEquals(listOf(older.uuid), repo.searchArchived("Zebra").map { it.uuid })
        assertEquals(listOf(newer.uuid), repo.searchArchived("Apple").map { it.uuid })
        assertTrue(repo.searchArchived("牛奶").none { it.uuid == secret.uuid })
        assertTrue(repo.searchArchived("秘密").isEmpty())
        assertTrue(repo.observeArchived().first().any { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))
        assertTrue(repo.isNoteLocked(repo.getNote(secret.uuid)!!))
        assertEquals("已锁定的笔记", NoteArchive.LOCKED_TITLE)

        val listed = repo.observeArchived().first()
        val arranged = ArchiveSort.arrange(
            listed.map { note ->
                ArchiveSortNote(
                    uuid = note.uuid,
                    title = if (repo.isNoteLocked(note)) NoteArchive.LOCKED_TITLE else repo.displayTitle(note),
                    updatedAt = note.updatedAt,
                    archivedAt = note.archivedAt,
                )
            },
            ArchiveSort.TITLE,
        )
        assertEquals(listed.map { it.uuid }.toSet(), arranged.map { it.uuid }.toSet())
        settings.setArchiveSort(ArchiveSort.UPDATED)
        assertEquals(ArchiveSort.UPDATED, settings.current().archiveSort)

        repo.unarchive(older.uuid)
        assertTrue(repo.observeArchived().first().none { it.uuid == older.uuid })
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertTrue(repo.searchArchived("秘密归档").any { it.uuid == secret.uuid })
    }

    @Test
    fun trashSearchAndSortRememberChoiceAndKeepDeletedNotebooks() = runBlocking {
        assertEquals(TrashSort.DEFAULT, settings.current().trashSort)
        settings.setTrashSort(TrashSort.TITLE)
        assertEquals(TrashSort.TITLE, settings.current().trashSort)
        settings.setTrashSort("nope")
        assertEquals(TrashSort.DEFAULT, settings.current().trashSort)

        val notebook = repo.createNotebook("旧本")
        val older = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Zebra 回收牛奶"))))
        val newer = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Apple 回收日记"))))
        repo.moveToTrash(older.uuid)
        repo.moveToTrash(newer.uuid)
        repo.deleteNotebook(notebook.uuid)

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密回收牛奶"))),
        )
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.moveToTrash(secret.uuid)
        repo.session.lockNotebook(locked.uuid)

        assertEquals(listOf(older.uuid), repo.searchTrash("Zebra").map { it.uuid })
        assertEquals(listOf(newer.uuid), repo.searchTrash("Apple").map { it.uuid })
        assertTrue(repo.searchTrash("牛奶").none { it.uuid == secret.uuid })
        assertTrue(repo.searchTrash("秘密").isEmpty())
        assertTrue(repo.trash().first().none { it.uuid == secret.uuid })
        assertTrue(repo.trashNotebooks().first().any { it.uuid == notebook.uuid })

        val listed = repo.trash().first()
        val arranged = TrashSort.arrange(
            listed.map { TrashSortNote(it.uuid, repo.displayTitle(it), it.deletedAt) },
            TrashSort.TITLE,
        )
        assertEquals(listed.map { it.uuid }.toSet(), arranged.map { it.uuid }.toSet())
        settings.setTrashSort(TrashSort.TITLE)
        assertEquals(TrashSort.TITLE, settings.current().trashSort)

        repo.restore(newer.uuid)
        assertTrue(repo.trash().first().none { it.uuid == newer.uuid })
        repo.restoreNotebook(notebook.uuid)
        assertTrue(repo.trashNotebooks().first().none { it.uuid == notebook.uuid })
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertTrue(repo.searchTrash("秘密回收").any { it.uuid == secret.uuid })
        repo.permanentlyDelete(older.uuid)
        assertTrue(repo.trash().first().none { it.uuid == older.uuid })
    }

    @Test
    fun countdownExportListsDaysAndStaysLocal() = runBlocking {
        val birthday = CountdownEntity(
            uuid = "cd-birthday",
            title = "生日",
            eventAt = System.currentTimeMillis() + 10L * 24 * 60 * 60 * 1000,
            countDown = true,
            repeatYearly = true,
            backgroundPath = null,
            createdAt = 1,
            updatedAt = 1,
            pinned = true,
        )
        val exam = CountdownEntity(
            uuid = "cd-exam",
            title = "考试",
            eventAt = birthday.eventAt + 86_400_000,
            countDown = true,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = 2,
            updatedAt = 2,
            pinned = false,
        )
        repo.upsertCountdown(birthday)
        repo.upsertCountdown(exam)
        val items = repo.allCountdowns().map {
            CountdownExportItem(it.title, it.eventAt, it.repeatYearly, it.pinned)
        }
        val markdown = CountdownExport.markdown(items)
        assertTrue(markdown.contains("生日"))
        assertTrue(markdown.contains("考试"))
        assertTrue(markdown.contains("每年重复：是"))
        assertTrue(markdown.contains("置顶：是"))
        assertTrue(markdown.contains("不是加密备份"))
        assertFalse(markdown.contains("上传到"))
        assertEquals("生日", repo.getCountdown(birthday.uuid)!!.title)
        assertEquals(2, repo.allCountdowns().size)
        assertTrue(CountdownExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
    }
}
