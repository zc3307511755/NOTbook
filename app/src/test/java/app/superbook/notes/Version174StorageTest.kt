package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.CalendarDayExport
import app.superbook.notes.domain.CalendarMonthJump
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.UnfinishedTodoExport
import app.superbook.notes.domain.UnfinishedTodoSearch
import app.superbook.notes.domain.UnfinishedTodoSort
import app.superbook.notes.domain.UpcomingReminderExport
import app.superbook.notes.domain.UpcomingReminderKind
import app.superbook.notes.domain.UpcomingReminderSearch
import app.superbook.notes.domain.UpcomingReminderSort
import app.superbook.notes.domain.UpcomingReminders
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version174StorageTest {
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
            settings.setUnfinishedTodoSort(UnfinishedTodoSort.DEFAULT)
            settings.setUpcomingReminderSort(UpcomingReminderSort.DEFAULT)
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setUnfinishedTodoSort(UnfinishedTodoSort.DEFAULT)
            settings.setUpcomingReminderSort(UpcomingReminderSort.DEFAULT)
            settings.setCalendarWeekStart(CalendarWeekStart.DEFAULT)
        }
    }

    @Test
    fun unfinishedTodoExportWritesVisibleTodosAndKeepsSearchAndSort() = runBlocking {
        val notebook = repo.createNotebook("生活")
        val milk = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "周末采购"),
                    NoteBlock.Todo(text = "买牛奶", checked = false),
                    NoteBlock.Todo(text = "已买鸡蛋", checked = true),
                ),
            ),
        )
        val exam = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "复习功课", checked = false))),
        )
        val done = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "已经勾完", checked = true))),
        )
        val lockedBook = repo.createNotebook("私密本")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Todo(text = "秘密待办牛奶", checked = false))),
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val plan = repo.unfinishedTodoExportPlan()
        assertEquals(2, plan.exported)
        val markdown = UnfinishedTodoExport.markdown(plan.items)
        assertTrue(markdown.contains("周末采购") || markdown.contains(repo.displayTitle(repo.getNote(milk.uuid)!!)))
        assertTrue(markdown.contains("生活"))
        assertTrue(markdown.contains("买牛奶"))
        assertTrue(markdown.contains("复习功课"))
        assertFalse(markdown.contains("已买鸡蛋"))
        assertFalse(markdown.contains("秘密待办牛奶"))
        assertFalse(markdown.contains("已经勾完"))
        assertTrue(markdown.contains("不是加密备份"))

        val searched = repo.searchUnfinishedTodos("买牛奶")
        assertEquals(listOf(milk.uuid), searched.map { it.uuid })
        settings.setUnfinishedTodoSort(UnfinishedTodoSort.TITLE)
        assertEquals(UnfinishedTodoSort.TITLE, settings.current().unfinishedTodoSort)
        assertTrue(UnfinishedTodoSearch.PLACEHOLDER.isNotBlank())
        assertTrue(repo.unfinishedTodos().any { it.uuid == exam.uuid })
        assertTrue(repo.unfinishedTodos().none { it.uuid == secret.uuid || it.uuid == done.uuid })

        repo.saveNote(
            milk.uuid,
            NoteDocument(listOf(NoteBlock.Todo(text = "买牛奶", checked = true), NoteBlock.Todo(text = "已买鸡蛋", checked = true))),
            notebook.uuid,
            repo.getNote(milk.uuid)!!.paperId,
        )
        repo.saveNote(
            exam.uuid,
            NoteDocument(listOf(NoteBlock.Todo(text = "复习功课", checked = true))),
            notebook.uuid,
            repo.getNote(exam.uuid)!!.paperId,
        )
        val empty = repo.unfinishedTodoExportPlan()
        assertEquals(0, empty.exported)
        assertEquals(UnfinishedTodoExport.EMPTY, UnfinishedTodoExport.resultMessage(0, 0))
        assertTrue(UnfinishedTodoExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(UnfinishedTodoExport.LOCKED_APP.contains("秘密待办牛奶"))

        assertTrue(repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.unfinishedTodoExportPlan()
        assertEquals(1, unlocked.exported)
        assertTrue(UnfinishedTodoExport.markdown(unlocked.items).contains("秘密待办牛奶"))
        assertNotNull(repo.getNote(done.uuid))
    }

    @Test
    fun upcomingReminderExportWritesVisibleTitlesAndKeepsSearchSortAndOpen() = runBlocking {
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        val open = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开提醒笔记"))))
        val lockedBook = repo.createNotebook("锁提醒")
        val secret = repo.createNote(
            notebookUuid = lockedBook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密提醒标题"))),
        )
        repo.upsertReminder(
            ReminderEntity(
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
            ReminderEntity(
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
        repo.upsertReminder(
            ReminderEntity(
                uuid = "daily",
                noteUuid = null,
                type = ReminderTypes.DAILY_WRITE,
                eventAt = now + 900_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.DAILY,
                enabled = true,
                requestCode = 23,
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

        val plan = repo.upcomingReminderExportPlan(now, zone)
        val markdown = UpcomingReminderExport.markdown(plan.items)
        assertTrue(plan.exported >= 3)
        assertTrue(markdown.contains("公开提醒笔记") || markdown.contains(repo.displayTitle(repo.getNote(open.uuid)!!)))
        assertTrue(markdown.contains(UpcomingReminders.GENERIC_NOTE))
        assertTrue(markdown.contains(UpcomingReminders.DAILY_TITLE))
        assertTrue(markdown.contains("期末考试"))
        assertFalse(markdown.contains("秘密提醒标题"))
        assertTrue(markdown.contains("不是加密备份"))
        val hidden = plan.items.first { it.titleHidden }
        assertEquals(UpcomingReminders.GENERIC_NOTE, hidden.title)

        val searched = repo.searchUpcomingReminders("公开提醒", now)
        assertEquals(listOf("open-soon"), searched.map { it.id })
        assertTrue(repo.searchUpcomingReminders("秘密提醒", now).isEmpty())
        settings.setUpcomingReminderSort(UpcomingReminderSort.TITLE)
        assertEquals(UpcomingReminderSort.TITLE, settings.current().upcomingReminderSort)
        assertTrue(UpcomingReminderSearch.PLACEHOLDER.isNotBlank())
        val listed = repo.upcomingReminders(now)
        assertTrue(listed.any { it.id == "open-soon" && it.canOpen && it.noteUuid == open.uuid })
        assertTrue(listed.any { it.kind == UpcomingReminderKind.DAILY })
        assertTrue(listed.any { it.countdownUuid == countdown.uuid })

        repo.upsertReminder(
            ReminderEntity(
                uuid = "open-soon",
                noteUuid = open.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 3_600_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = false,
                requestCode = 21,
                updatedAt = now,
            ),
        )
        repo.upsertReminder(
            ReminderEntity(
                uuid = "secret-soon",
                noteUuid = secret.uuid,
                type = ReminderTypes.NOTE,
                eventAt = now + 7_200_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.NONE,
                enabled = false,
                requestCode = 22,
                updatedAt = now,
            ),
        )
        repo.upsertReminder(
            ReminderEntity(
                uuid = "daily",
                noteUuid = null,
                type = ReminderTypes.DAILY_WRITE,
                eventAt = now + 900_000L,
                leadTimeMinutes = 0,
                repeatRule = RepeatRules.DAILY,
                enabled = false,
                requestCode = 23,
                updatedAt = now,
            ),
        )
        repo.setCountdownReminder(countdown, false)
        val empty = repo.upcomingReminderExportPlan(now, zone)
        assertEquals(0, empty.exported)
        assertEquals(UpcomingReminderExport.EMPTY, UpcomingReminderExport.resultMessage(0))
        assertTrue(UpcomingReminderExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(UpcomingReminderExport.LOCKED_APP.contains("秘密提醒标题"))

        repo.upsertReminder(
            ReminderEntity(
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
        assertTrue(repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.upcomingReminderExportPlan(now, zone)
        assertTrue(UpcomingReminderExport.markdown(unlocked.items).contains("秘密提醒标题"))
    }

    @Test
    fun calendarDayExportWritesVisibleNotesForCurrentModeAndKeepsCalendarActions() = runBlocking {
        val zone = TimeZone.getDefault()
        val today = CalendarNotes.today(zone = zone)
        val notebook = repo.createNotebook("日记")
        val createdToday = repo.createNoteForDay(today.year, today.month, today.day, notebook.uuid)
        repo.saveNote(
            createdToday.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "当天可见标题"), NoteBlock.Paragraph(text = "当天可见正文"))),
            notebook.uuid,
            createdToday.paperId,
        )
        val otherDay = if (today.day == 1) 2 else 1
        val other = repo.createNoteForDay(today.year, today.month, otherDay, notebook.uuid)
        repo.saveNote(
            other.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "另一天标题"), NoteBlock.Paragraph(text = "另一天正文"))),
            notebook.uuid,
            other.paperId,
        )
        val lockedBook = repo.createNotebook("锁日历")
        val secret = repo.createNoteForDay(today.year, today.month, today.day, lockedBook.uuid)
        repo.saveNote(
            secret.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密当天标题"), NoteBlock.Paragraph(text = "秘密当天正文"))),
            lockedBook.uuid,
            secret.paperId,
        )
        repo.encryptNotebook(lockedBook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedBook.uuid)

        val createdPlan = repo.calendarDayExportPlan(today.year, today.month, today.day, CalendarTimeMode.CREATED, zone)
        assertEquals(1, createdPlan.exported)
        assertEquals(1, createdPlan.skippedLocked)
        val createdMarkdown = CalendarDayExport.markdown(
            createdPlan.items,
            createdPlan.year,
            createdPlan.month,
            createdPlan.day,
            createdPlan.mode,
        )
        assertTrue(createdMarkdown.contains("当天可见正文"))
        assertTrue(createdMarkdown.contains("日历方式：创建时间"))
        assertFalse(createdMarkdown.contains("秘密当天标题"))
        assertFalse(createdMarkdown.contains("秘密当天正文"))
        assertFalse(createdMarkdown.contains("另一天正文"))
        assertTrue(createdMarkdown.contains("不是加密备份"))

        val updatedPlan = repo.calendarDayExportPlan(today.year, today.month, today.day, CalendarTimeMode.UPDATED, zone)
        assertTrue(updatedPlan.items.any { it.body.contains("当天可见正文") })
        assertTrue(CalendarDayExport.markdown(updatedPlan.items, today.year, today.month, today.day, CalendarTimeMode.UPDATED).contains("日历方式：更新时间"))

        val visibleDay = repo.notesOnCalendarDay(today.year, today.month, today.day, CalendarTimeMode.CREATED)
        assertTrue(visibleDay.any { it.uuid == createdToday.uuid })
        assertTrue(visibleDay.none { it.uuid == secret.uuid })

        val jumped = CalendarMonthJump.apply(today.year.toString(), today.month.toString(), today)
        assertNotNull(jumped)
        assertEquals(today.day, jumped!!.selectedDay)
        settings.setCalendarWeekStart(CalendarWeekStart.SUNDAY)
        assertEquals(CalendarWeekStart.SUNDAY, settings.current().calendarWeekStart)
        assertEquals(CalendarNotes.TODAY, "今天")
        val created = repo.createNoteForDay(today.year, today.month, today.day, notebook.uuid)
        assertNotNull(repo.getNote(created.uuid))

        val emptyDay = if (today.day > 2) today.day - 2 else today.day + 2
        val empty = repo.calendarDayExportPlan(today.year, today.month, emptyDay.coerceIn(1, CalendarNotes.daysInMonth(today.year, today.month, zone)), CalendarTimeMode.CREATED, zone)
        if (empty.exported == 0 && empty.skippedLocked == 0) {
            assertEquals(CalendarDayExport.EMPTY, CalendarDayExport.resultMessage(0, 0))
        }
        assertTrue(CalendarDayExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(CalendarDayExport.LOCKED_APP.contains("秘密当天标题"))

        assertTrue(repo.unlockNotebook(lockedBook.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.calendarDayExportPlan(today.year, today.month, today.day, CalendarTimeMode.CREATED, zone)
        assertTrue(unlocked.exported >= 2)
        assertEquals(0, unlocked.skippedLocked)
        assertTrue(
            CalendarDayExport.markdown(unlocked.items, today.year, today.month, today.day, CalendarTimeMode.CREATED)
                .contains("秘密当天正文"),
        )
    }
}
