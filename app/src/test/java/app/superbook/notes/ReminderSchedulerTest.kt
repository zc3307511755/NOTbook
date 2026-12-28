package app.superbook.notes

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
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.reminder.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderSchedulerTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var scheduler: ReminderScheduler

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        repo = NotesRepository(db, AttachmentStore(context), SettingsStore(context), UnlockSession())
        scheduler = ReminderScheduler(context, repo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun expiredOneShotReminderIsTurnedOff() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "过期"))))
        val reminder = ReminderEntity(
            uuid = "rem-expired",
            noteUuid = note.uuid,
            type = ReminderTypes.NOTE,
            eventAt = System.currentTimeMillis() - 60_000L,
            leadTimeMinutes = 0,
            repeatRule = RepeatRules.NONE,
            enabled = true,
            requestCode = 5101,
            updatedAt = System.currentTimeMillis(),
        )
        repo.upsertReminder(reminder)
        scheduler.schedule(reminder)
        assertFalse(repo.reminderFor(note.uuid)!!.enabled)
    }
}
