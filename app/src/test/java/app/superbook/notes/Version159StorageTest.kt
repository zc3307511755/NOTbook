package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.DefaultNewNoteNotebook
import app.superbook.notes.domain.LastMainTab
import app.superbook.notes.domain.NotebookNameSearch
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version159StorageTest {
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
            settings.setDefaultNewNoteNotebook(null)
            settings.setLastMainTab("")
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setDefaultNewNoteNotebook(null)
            settings.setLastMainTab("")
        }
    }

    @Test
    fun notebookSearchUsesLiveNamesAndDoesNotSearchNoteBodies() = runBlocking {
        val diary = repo.createNotebook("日记本")
        val work = repo.createNotebook("Work Notes")
        val locked = repo.createNotebook("私密日记")
        repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "只在正文里出现的词"))),
        )
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定标题"))),
        )
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        val gone = repo.createNotebook("日记旧本")
        repo.deleteNotebook(gone.uuid)

        val live = repo.notebooks().first()
        assertTrue(live.none { it.uuid == gone.uuid })
        val byChinese = NotebookNameSearch.filter(live, "日记")
        assertEquals(setOf(diary.uuid, locked.uuid), byChinese.map { it.uuid }.toSet())
        assertEquals(listOf(work.uuid), NotebookNameSearch.filter(live, "work").map { it.uuid })
        assertTrue(NotebookNameSearch.filter(live, "只在正文里出现的词").isEmpty())
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))
        assertFalse(live.any { it.deletedAt != null })
    }

    @Test
    fun defaultNotebookPersistsFallsBackAndDoesNotWriteLockedNotes() = runBlocking {
        val diary = repo.createNotebook("日记")
        settings.setDefaultNewNoteNotebook(diary.uuid)
        assertEquals(diary.uuid, settings.current().defaultNewNoteNotebook)

        val ready = DefaultNewNoteNotebook.resolve(
            settings.current().defaultNewNoteNotebook,
            repo.allNotebooks(),
            session.unlockedNotebookIds(),
        )
        val created = repo.createNote(notebookUuid = DefaultNewNoteNotebook.notebookUuidOrNull(ready))
        assertEquals(diary.uuid, created.notebookUuid)

        val inside = repo.createNote(notebookUuid = diary.uuid)
        assertEquals(diary.uuid, inside.notebookUuid)

        val fromCalendar = repo.createNoteForDay(2027, 1, 2)
        assertNull(fromCalendar.notebookUuid)
        val fromTemplate = repo.createNote(templateUuid = null)
        assertNull(fromTemplate.notebookUuid)

        repo.deleteNotebook(diary.uuid)
        val afterDelete = DefaultNewNoteNotebook.resolve(
            settings.current().defaultNewNoteNotebook,
            repo.allNotebooks(),
            session.unlockedNotebookIds(),
        )
        assertEquals(DefaultNewNoteNotebook.Destination.Uncategorized, afterDelete)
        val fallback = repo.createNote(notebookUuid = DefaultNewNoteNotebook.notebookUuidOrNull(afterDelete))
        assertNull(fallback.notebookUuid)

        val locked = repo.createNotebook("锁本")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        settings.setDefaultNewNoteNotebook(locked.uuid)
        val needsUnlock = DefaultNewNoteNotebook.resolve(
            settings.current().defaultNewNoteNotebook,
            repo.allNotebooks(),
            session.unlockedNotebookIds(),
        )
        assertTrue(needsUnlock is DefaultNewNoteNotebook.Destination.NeedsUnlock)
        val refused = runCatching { repo.createNote(notebookUuid = locked.uuid) }
        assertTrue(refused.isFailure)
        assertTrue(repo.allNotes().none { it.notebookUuid == locked.uuid && it.deletedAt == null && it.title.contains("不该写入") })

        settings.setDefaultNewNoteNotebook(null)
        assertEquals("", settings.current().defaultNewNoteNotebook)
    }

    @Test
    fun lastMainTabPersistsOnThisDeviceAndIgnoresCountdown() = runBlocking {
        assertEquals("", settings.current().lastMainTab)
        settings.setLastMainTab(LastMainTab.NOTEBOOKS)
        assertEquals(LastMainTab.NOTEBOOKS, settings.current().lastMainTab)
        settings.setLastMainTab(LastMainTab.TIMELINE)
        assertEquals(LastMainTab.TIMELINE, settings.current().lastMainTab)
        settings.setLastMainTab(LastMainTab.COUNTDOWN)
        assertEquals("", settings.current().lastMainTab)
        settings.setLastMainTab(LastMainTab.NOTEBOOKS)
        assertEquals(
            LastMainTab.NOTEBOOKS,
            LastMainTab.resolve(settings.current().lastMainTab, listOf("timeline", "notebooks", "countdown")),
        )
    }
}
