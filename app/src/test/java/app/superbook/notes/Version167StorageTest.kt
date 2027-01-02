package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CalendarMonthJump
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.CountdownDuplicate
import app.superbook.notes.domain.CountdownListSort
import app.superbook.notes.domain.CountdownListSortItem
import app.superbook.notes.domain.CountdownNameSearch
import app.superbook.notes.domain.UnfinishedTodoSearch
import app.superbook.notes.domain.UnfinishedTodoSort
import app.superbook.notes.domain.UnfinishedTodos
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
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version167StorageTest {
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
            settings.setCountdownListSort(CountdownListSort.DEFAULT)
            settings.setUnfinishedTodoSort(UnfinishedTodoSort.DEFAULT)
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setCountdownListSort(CountdownListSort.DEFAULT)
            settings.setUnfinishedTodoSort(UnfinishedTodoSort.DEFAULT)
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
        }
    }

    @Test
    fun countdownAndTodoSortRememberChoicesAndKeepExistingActions() = runBlocking {
        assertEquals(CountdownListSort.DEFAULT, settings.current().countdownListSort)
        settings.setCountdownListSort(CountdownListSort.NAME)
        assertEquals(CountdownListSort.NAME, settings.current().countdownListSort)
        settings.setCountdownListSort("nope")
        assertEquals(CountdownListSort.DEFAULT, settings.current().countdownListSort)

        assertEquals(UnfinishedTodoSort.DEFAULT, settings.current().unfinishedTodoSort)
        settings.setUnfinishedTodoSort(UnfinishedTodoSort.UNCHECKED)
        assertEquals(UnfinishedTodoSort.UNCHECKED, settings.current().unfinishedTodoSort)
        settings.setUnfinishedTodoSort("nope")
        assertEquals(UnfinishedTodoSort.DEFAULT, settings.current().unfinishedTodoSort)

        val later = CountdownEntity(
            uuid = "cd-later",
            title = "Zebra 纪念日",
            eventAt = 3_000,
            countDown = true,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = 1,
            updatedAt = 1,
            pinned = true,
        )
        val sooner = CountdownEntity(
            uuid = "cd-soon",
            title = "apple 考试",
            eventAt = 1_000,
            countDown = true,
            repeatYearly = true,
            backgroundPath = null,
            createdAt = 1,
            updatedAt = 1,
            pinned = false,
        )
        repo.upsertCountdown(later)
        repo.upsertCountdown(sooner)
        val stored = repo.countdowns().first()
        val arranged = CountdownListSort.arrange(
            stored.map { CountdownListSortItem(it.uuid, it.title, it.eventAt, it.pinned) },
            CountdownListSort.NAME,
        )
        assertEquals(listOf("cd-later", "cd-soon"), arranged.map { it.uuid })
        val searched = CountdownNameSearch.filter(stored, "考试") { it.title }
        assertEquals(listOf("cd-soon"), searched.map { it.uuid })

        repo.upsertCountdown(later.copy(pinned = false, updatedAt = 2))
        assertFalse(repo.getCountdown(later.uuid)!!.pinned)
        val copy = repo.duplicateCountdown(sooner.uuid)
        assertTrue(copy.copy.title.contains("副本"))
        assertEquals(CountdownDuplicate.ACTION, "复制")
        repo.deleteCountdown(copy.copy.uuid)
        assertEquals(2, repo.allCountdowns().size)

        val milk = repo.createNote(
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "Zebra 购物"),
                    NoteBlock.Todo(text = "买牛奶", checked = false),
                ),
            ),
        )
        val diary = repo.createNote(
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "apple 日记"),
                    NoteBlock.Todo(text = "写完", checked = false),
                    NoteBlock.Todo(text = "再写", checked = false),
                    NoteBlock.Todo(text = "改完", checked = false),
                ),
            ),
        )
        db.notes().upsert(repo.getNote(milk.uuid)!!.copy(updatedAt = 10))
        db.notes().upsert(repo.getNote(diary.uuid)!!.copy(updatedAt = 30))

        val lockedBook = repo.createNotebook("私密本")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "秘密标题"),
                    NoteBlock.Todo(text = "秘密待办", checked = false),
                    NoteBlock.Todo(text = "更多秘密", checked = false),
                    NoteBlock.Todo(text = "还是秘密", checked = false),
                    NoteBlock.Todo(text = "仍然秘密", checked = false),
                ),
            ),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val listed = repo.unfinishedTodos()
        assertTrue(listed.none { it.uuid == secret.uuid })
        assertTrue(listed.none { it.title.contains("秘密") })
        assertTrue(repo.lockedLiveNoteCount() >= 1)
        assertTrue(UnfinishedTodos.SKIPPED_LOCKED.contains("不会显示"))
        assertEquals(
            listOf(diary.uuid, milk.uuid),
            UnfinishedTodoSort.arrange(listed, UnfinishedTodoSort.UPDATED).map { it.uuid },
        )
        assertEquals(
            listOf(diary.uuid, milk.uuid),
            UnfinishedTodoSort.arrange(listed, UnfinishedTodoSort.TITLE).map { it.uuid },
        )
        assertEquals(
            listOf(diary.uuid, milk.uuid),
            UnfinishedTodoSort.arrange(listed, UnfinishedTodoSort.UNCHECKED).map { it.uuid },
        )
        val searchedTodos = UnfinishedTodoSearch.filter(listed, "牛奶")
        assertEquals(listOf(milk.uuid), UnfinishedTodoSort.arrange(searchedTodos, UnfinishedTodoSort.TITLE).map { it.uuid })
        assertTrue(repo.searchUnfinishedTodos("秘密").isEmpty())

        repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        assertTrue(repo.unfinishedTodos().any { it.uuid == secret.uuid })
    }

    @Test
    fun calendarMonthJumpKeepsLockedNotesHiddenAndAllowsCreate() = runBlocking {
        val zone = TimeZone.getDefault()
        val today = CalendarNotes.today(zone = zone)
        val jumped = CalendarMonthJump.apply("2026", "8", today)!!
        assertEquals(2026, jumped.year)
        assertEquals(8, jumped.month)
        assertEquals(1, jumped.selectedDay)

        settings.setCalendarWeekStart(CalendarWeekStart.SUNDAY)
        assertEquals(CalendarWeekStart.SUNDAY, settings.current().calendarWeekStart)
        // 2026-08-01 is Saturday. Sunday-start lead is 6, Monday-start lead is 5.
        assertEquals(6, CalendarNotes.weekdayOfFirst(2026, 8, zone, settings.current().calendarWeekStart))
        assertEquals(5, CalendarNotes.weekdayOfFirst(2026, 8, zone, CalendarWeekStart.MONDAY))

        val created = repo.createNoteForDay(jumped.year, jumped.month, jumped.selectedDay)
        val lockedBook = repo.createNotebook("锁日历")
        val secret = repo.createNoteForDay(jumped.year, jumped.month, jumped.selectedDay, notebookUuid = lockedBook.uuid)
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val dayNotes = repo.notesOnCalendarDay(jumped.year, jumped.month, jumped.selectedDay, CalendarTimeMode.CREATED)
        assertTrue(dayNotes.any { it.uuid == created.uuid })
        assertTrue(dayNotes.none { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))

        val cancelled = CalendarMonthJump.apply("2026", "8", today, cancelled = true)
        assertEquals(null, cancelled)
        val invalid = CalendarMonthJump.apply("nope", "8", today)
        assertEquals(null, invalid)

        val currentMonth = CalendarMonthJump.apply(today.year.toString(), today.month.toString(), today)!!
        assertEquals(today.day, currentMonth.selectedDay)

        repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        assertTrue(
            repo.notesOnCalendarDay(jumped.year, jumped.month, jumped.selectedDay, CalendarTimeMode.CREATED)
                .any { it.uuid == secret.uuid },
        )
    }
}
