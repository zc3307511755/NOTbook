package app.superbook.notes

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.ReminderSnooze
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.reminder.ReminderScheduler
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Version148StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var settings: SettingsStore
    private lateinit var scheduler: ReminderScheduler
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.inMemory(context)
        settings = SettingsStore(context)
        repo = NotesRepository(db, AttachmentStore(context), settings, UnlockSession())
        scheduler = ReminderScheduler(context, repo, settings)
        runBlocking {
            settings.setEditorTextSize(EditorTextSize.STANDARD)
            settings.reminderSnoozes().forEach { settings.removeReminderSnooze(it.reminderUuid) }
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.setEditorTextSize(EditorTextSize.STANDARD)
            settings.reminderSnoozes().forEach { settings.removeReminderSnooze(it.reminderUuid) }
        }
    }

    @Test
    fun editorTextSizePersistsOnThisDeviceAndDefaultsStandard() = runBlocking {
        assertEquals(EditorTextSize.STANDARD, settings.current().editorTextSize)
        settings.setEditorTextSize(EditorTextSize.LARGE)
        assertEquals(EditorTextSize.LARGE, settings.current().editorTextSize)
        settings.setEditorTextSize(EditorTextSize.SMALL)
        assertEquals(EditorTextSize.SMALL, settings.current().editorTextSize)
        settings.setEditorTextSize("huge")
        assertEquals(EditorTextSize.STANDARD, settings.current().editorTextSize)
    }

    @Test
    fun underlineAndStrikethroughSurviveSaveAndOldJsonStillOpens() = runBlocking {
        val note = repo.createNote(
            document = NoteDocument(
                listOf(NoteBlock.Paragraph(text = "格式", underline = true, strikethrough = true, bold = true)),
            ),
        )
        val opened = repo.decodeDocument(repo.getNote(note.uuid)!!)
        val paragraph = opened.blocks.single() as NoteBlock.Paragraph
        assertTrue(paragraph.underline)
        assertTrue(paragraph.strikethrough)
        assertTrue(paragraph.bold)
        val old = NoteDocument.parse(
            """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记","firstLineIndent":false,"heading":false,"bold":true,"italic":false}]}""",
        )
        assertEquals("旧笔记", old.blocks.single().plainText())
        assertTrue((old.blocks.single() as NoteBlock.Paragraph).bold)
        assertFalse((old.blocks.single() as NoteBlock.Paragraph).underline)
    }

    @Test
    fun snoozeReschedulesLocallyWithoutOpeningLockedNote() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定标题"))))
        val reminder = ReminderEntity(
            uuid = "rem-snooze",
            noteUuid = note.uuid,
            type = ReminderTypes.NOTE,
            eventAt = System.currentTimeMillis() + 3_600_000L,
            leadTimeMinutes = 0,
            repeatRule = RepeatRules.NONE,
            enabled = false,
            requestCode = 6101,
            updatedAt = System.currentTimeMillis(),
        )
        repo.upsertReminder(reminder)
        val before = System.currentTimeMillis()
        assertTrue(scheduler.scheduleSnooze(reminder.uuid, ReminderSnooze.TEN_MINUTES, notifyId = 42))
        val stored = settings.reminderSnoozes().single { it.reminderUuid == reminder.uuid }
        assertEquals(reminder.uuid, stored.reminderUuid)
        assertEquals(note.uuid, stored.noteUuid)
        assertTrue(stored.fireAt >= before + ReminderSnooze.delayMs(ReminderSnooze.TEN_MINUTES) - 2_000L)
        assertTrue(settings.current().lastScheduleResult.contains("不保证"))
        scheduler.rescheduleAll()
        assertNotNull(settings.reminderSnoozes().firstOrNull { it.reminderUuid == reminder.uuid })
        scheduler.cancelWithSnooze(reminder.requestCode)
        assertTrue(settings.reminderSnoozes().none { it.reminderUuid == reminder.uuid })
    }

    @Test
    fun hourSnoozeAndDailyReminderStayIndependentOfTestReminder() = runBlocking {
        settings.setDailyReminder(true, 21, 0)
        val daily = ReminderEntity(
            uuid = "daily-snooze",
            noteUuid = null,
            type = ReminderTypes.DAILY_WRITE,
            eventAt = System.currentTimeMillis() + 3_600_000L,
            leadTimeMinutes = 0,
            repeatRule = RepeatRules.DAILY,
            enabled = true,
            requestCode = 100_001,
            updatedAt = System.currentTimeMillis(),
        )
        repo.upsertReminder(daily)
        assertTrue(scheduler.scheduleSnooze(daily.uuid, ReminderSnooze.ONE_HOUR, notifyId = 7))
        val stored = settings.reminderSnoozes().single()
        assertEquals(ReminderTypes.DAILY_WRITE, stored.type)
        val testResult = scheduler.scheduleTestReminder(delayMs = 60_000L)
        assertTrue(testResult.contains("测试提醒"))
        scheduler.clearSnooze(daily.uuid)
        assertTrue(settings.reminderSnoozes().isEmpty())
    }
}
