package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.CountdownExport
import app.superbook.notes.domain.CountdownExportItem
import app.superbook.notes.domain.CountdownImport
import app.superbook.notes.domain.NotebookListSort
import app.superbook.notes.domain.NotebookListSortItem
import app.superbook.notes.domain.NotebookLiveCount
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
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version166StorageTest {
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
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
            settings.setNotebookListSort(NotebookListSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
            settings.setNotebookListSort(NotebookListSort.DEFAULT)
        }
    }

    @Test
    fun countdownImportAddsDaysWithoutChangingExisting() = runBlocking {
        val existing = CountdownEntity(
            uuid = "cd-keep",
            title = "原来的日子",
            eventAt = System.currentTimeMillis() + 3L * 24 * 60 * 60 * 1000,
            countDown = true,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = 1,
            updatedAt = 1,
            pinned = false,
        )
        repo.upsertCountdown(existing)
        val zone = TimeZone.getDefault()
        val calendar = Calendar.getInstance(zone).apply {
            set(2027, Calendar.JUNE, 8, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val markdown = CountdownExport.markdown(
            listOf(CountdownExportItem("新的生日", calendar.timeInMillis, repeatYearly = true, pinned = true)),
        )
        val parsed = CountdownImport.parse(markdown, zone)
        assertEquals(1, parsed.items.size)
        val imported = repo.importCountdownDays(parsed.items)
        assertEquals(1, imported)
        val all = repo.allCountdowns()
        assertEquals(2, all.size)
        assertEquals("原来的日子", repo.getCountdown(existing.uuid)!!.title)
        assertFalse(repo.getCountdown(existing.uuid)!!.pinned)
        val created = all.first { it.uuid != existing.uuid }
        assertEquals("新的生日", created.title)
        assertTrue(created.repeatYearly)
        assertTrue(created.pinned)
        assertTrue(created.uuid != existing.uuid)

        val empty = CountdownImport.parse("没有日子", zone)
        assertTrue(empty.items.isEmpty())
        assertEquals(2, repo.allCountdowns().size)
        assertTrue(CountdownImport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(CountdownImport.LOCAL_ONLY.contains("上传到云"))
    }

    @Test
    fun calendarWeekStartAndNotebookSortRememberChoicesAndHideLockedNotes() = runBlocking {
        assertEquals(CalendarWeekStart.DEFAULT, settings.current().calendarWeekStart)
        settings.setCalendarWeekStart(CalendarWeekStart.SUNDAY)
        assertEquals(CalendarWeekStart.SUNDAY, settings.current().calendarWeekStart)
        settings.setCalendarWeekStart("nope")
        assertEquals(CalendarWeekStart.DEFAULT, settings.current().calendarWeekStart)

        assertEquals(NotebookListSort.DEFAULT, settings.current().notebookListSort)
        settings.setNotebookListSort(NotebookListSort.COUNT)
        assertEquals(NotebookListSort.COUNT, settings.current().notebookListSort)
        settings.setNotebookListSort("nope")
        assertEquals(NotebookListSort.DEFAULT, settings.current().notebookListSort)

        val zone = TimeZone.getDefault()
        val today = CalendarNotes.today(zone = zone)
        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密日历牛奶"))),
        )
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        val visible = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "可见日历"))))
        val dayNotes = repo.notesOnCalendarDay(today.year, today.month, today.day, CalendarTimeMode.CREATED)
        assertTrue(dayNotes.any { it.uuid == visible.uuid })
        assertTrue(dayNotes.none { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))

        val open = repo.createNotebook("工作")
        repo.createNote(notebookUuid = open.uuid, document = NoteDocument(listOf(NoteBlock.Paragraph(text = "工作笔记"))))
        val listed = repo.notebooks().first()
        val live = repo.observeActiveNotes().first()
        val counts = NotebookLiveCount.countsByNotebook(live)
        val arranged = NotebookListSort.arrange(
            listed.mapIndexed { index, notebook ->
                val unlocked = repo.session.isNotebookUnlocked(notebook.uuid)
                NotebookListSortItem(
                    uuid = notebook.uuid,
                    name = notebook.name,
                    pinned = notebook.pinnedAt != null,
                    liveCount = if (NotebookLiveCount.revealsHiddenCount(notebook, unlocked)) null else (counts[notebook.uuid] ?: 0),
                    manualIndex = index,
                )
            },
            NotebookListSort.COUNT,
        )
        assertEquals(listed.map { it.uuid }.toSet(), arranged.map { it.uuid }.toSet())
        assertTrue(arranged.last { it.liveCount == null }.uuid == locked.uuid || arranged.any { it.uuid == locked.uuid && it.liveCount == null })
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertTrue(repo.notesOnCalendarDay(today.year, today.month, today.day, CalendarTimeMode.CREATED).any { it.uuid == secret.uuid })
    }
}
