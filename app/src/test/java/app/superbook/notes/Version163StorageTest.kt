package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.UpcomingReminderSearch
import app.superbook.notes.domain.UpcomingReminders
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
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
class Version163StorageTest {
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
    fun unfinishedTodoSearchFindsVisibleLiveNotesOnly() = runBlocking {
        val notebook = repo.createNotebook("生活")
        val milk = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "周末采购"),
                    NoteBlock.Todo(text = "买牛奶", checked = false),
                ),
            ),
        )
        val exam = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "复习功课", checked = false))),
        )
        val archived = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "买牛奶已归档", checked = false))),
        )
        val trashed = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "买牛奶已删除", checked = false))),
        )
        repo.archive(archived.uuid)
        repo.moveToTrash(trashed.uuid)

        val lockedBook = repo.createNotebook("私密本")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "秘密待办牛奶", checked = false))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val byTodo = repo.searchUnfinishedTodos("买牛奶")
        assertEquals(listOf(milk.uuid), byTodo.map { it.uuid })
        assertEquals(listOf(milk.uuid), repo.searchUnfinishedTodos("周末").map { it.uuid })
        assertEquals(listOf(milk.uuid, exam.uuid).sorted(), repo.searchUnfinishedTodos("生活").map { it.uuid }.sorted())
        assertTrue(repo.searchUnfinishedTodos("没有这个词").isEmpty())
        assertTrue(repo.searchUnfinishedTodos("牛奶").none { it.uuid == archived.uuid || it.uuid == trashed.uuid || it.uuid == secret.uuid })
        assertTrue(repo.searchUnfinishedTodos("私密本").isEmpty())
        assertTrue(repo.searchUnfinishedTodos("秘密").isEmpty())
        assertTrue(repo.unfinishedTodos().none { it.uuid == secret.uuid })
        assertTrue(repo.lockedLiveNoteCount() >= 1)

        repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        assertEquals(listOf(secret.uuid), repo.searchUnfinishedTodos("秘密待办").map { it.uuid })
        assertEquals("私密本", repo.searchUnfinishedTodos("私密本").single().notebookName)
    }

    @Test
    fun upcomingReminderSearchHidesLockedTitlesAndKeepsOpenTargets() = runBlocking {
        val now = System.currentTimeMillis()
        val open = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开提醒笔记"))))
        val lockedBook = repo.createNotebook("锁提醒")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密提醒标题"))),
        )
        repo.upsertReminder(
            app.superbook.notes.data.db.ReminderEntity(
                uuid = "open-soon",
                noteUuid = open.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 3_600_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = true,
                requestCode = 21,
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
                requestCode = 22,
                updatedAt = now,
            ),
        )
        val countdown = CountdownEntity(
            uuid = "cd-exam",
            title = "期末考试",
            eventAt = now + 10L * 24 * 60 * 60 * 1000,
            countDown = true,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = now,
            updatedAt = now,
            pinned = false,
        )
        repo.upsertCountdown(countdown)
        repo.setCountdownReminder(countdown, true)
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val foundOpen = repo.searchUpcomingReminders("公开提醒", now)
        assertEquals(listOf("open-soon"), foundOpen.map { it.id })
        assertTrue(foundOpen.single().canOpen)
        assertEquals(open.uuid, foundOpen.single().noteUuid)

        assertTrue(repo.searchUpcomingReminders("秘密提醒", now).isEmpty())
        assertTrue(repo.searchUpcomingReminders("秘密", now).none { it.noteUuid == secret.uuid && it.title.contains("秘密") })
        val generic = repo.searchUpcomingReminders("笔记提醒", now)
        assertTrue(generic.any { it.id == "secret-soon" && it.title == UpcomingReminders.GENERIC_NOTE && it.titleHidden })
        assertTrue(generic.none { it.title.contains("秘密") })

        val examHits = repo.searchUpcomingReminders("期末", now)
        assertTrue(examHits.any { it.countdownUuid == countdown.uuid && it.title.contains("期末考试") })

        val hiddenItem = repo.upcomingReminders(now).first { it.id == "secret-soon" }
        val time = UpcomingReminderSearch.timeText(hiddenItem.fireAt)
        assertTrue(repo.searchUpcomingReminders(time, now).any { it.id == "secret-soon" })
        assertTrue(UpcomingReminders.DELIVERY_NOTICE.contains("不等于保证送达"))

        repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        val unlocked = repo.searchUpcomingReminders("秘密提醒", now)
        assertEquals(listOf("secret-soon"), unlocked.map { it.id })
        assertTrue(unlocked.single().canOpen)
        assertEquals(secret.uuid, unlocked.single().noteUuid)
    }

    @Test
    fun calendarTodayKeepsLockedNotesHiddenOnSelectedDay() = runBlocking {
        val zone = TimeZone.getDefault()
        val today = CalendarNotes.today(zone = zone)
        val visible = repo.createNoteForDay(today.year, today.month, today.day)
        val lockedBook = repo.createNotebook("锁日历")
        val secret = repo.createNoteForDay(today.year, today.month, today.day, notebookUuid = lockedBook.uuid)
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val jumped = CalendarNotes.today(zone = zone)
        assertEquals(today.year, jumped.year)
        assertEquals(today.month, jumped.month)
        assertEquals(today.day, jumped.day)
        val dayNotes = repo.notesOnCalendarDay(jumped.year, jumped.month, jumped.day, CalendarTimeMode.CREATED)
        assertTrue(dayNotes.any { it.uuid == visible.uuid })
        assertTrue(dayNotes.none { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))

        repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        val unlockedDay = repo.notesOnCalendarDay(jumped.year, jumped.month, jumped.day, CalendarTimeMode.CREATED)
        assertTrue(unlockedDay.any { it.uuid == secret.uuid })
    }
}
