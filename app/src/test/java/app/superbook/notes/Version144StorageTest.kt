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
import app.superbook.notes.domain.CountdownReminderMath
import app.superbook.notes.domain.ListDensity
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.reminder.ReminderScheduler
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version144StorageTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private lateinit var settings: SettingsStore
    private lateinit var scheduler: ReminderScheduler

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        settings = SettingsStore(context)
        repo = NotesRepository(db, AttachmentStore(context), settings, UnlockSession())
        scheduler = ReminderScheduler(context, repo, settings)
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearRecentSearches()
            settings.setListDensity(ListDensity.COMFORTABLE)
        }
    }

    @Test
    fun recentSearchRetentionAndClearStayOnDevice() = runBlocking {
        settings.clearRecentSearches()
        settings.rememberRecentSearch("季度计划")
        settings.rememberRecentSearch("购物清单")
        settings.rememberRecentSearch("季度计划")
        assertEquals(listOf("季度计划", "购物清单"), settings.current().recentSearches)
        settings.rememberRecentSearch("私密日记", lockedNotebookNames = listOf("私密日记"))
        assertEquals(listOf("季度计划", "购物清单"), settings.current().recentSearches)
        settings.clearRecentSearches()
        assertTrue(settings.current().recentSearches.isEmpty())
    }

    @Test
    fun densityPreferenceDefaultsComfortableAndPersistsCompact() = runBlocking {
        settings.setListDensity(ListDensity.COMFORTABLE)
        assertEquals(ListDensity.COMFORTABLE, settings.current().listDensity)
        settings.setListDensity(ListDensity.COMPACT)
        assertEquals(ListDensity.COMPACT, settings.current().listDensity)
        settings.setListDensity("nope")
        assertEquals(ListDensity.COMFORTABLE, settings.current().listDensity)
    }

    @Test
    fun localBackupNoticeDismissalIsRemembered() = runBlocking {
        assertFalse(settings.current().localBackupNoticeDismissed)
        settings.dismissLocalBackupNotice()
        assertTrue(settings.current().localBackupNoticeDismissed)
    }

    @Test
    fun lockedNotebookSearchStillHidesContent() = runBlocking {
        val notebook = repo.createNotebook("锁住的本")
        val note = repo.createNote(
            notebookUuid = notebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "不该被搜到的句子"))),
        )
        repo.encryptNotebook(notebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(notebook.uuid)
        assertTrue(repo.search("不该被搜到的句子").isEmpty())
        assertTrue(repo.search("锁住的本").isEmpty())
        assertTrue(repo.lockedNotebookNames().contains("锁住的本"))
        assertTrue(repo.getNote(note.uuid) != null)
    }

    @Test
    fun countdownReminderUsesExistingSchedulerAndCanBeCancelled() = runBlocking {
        val day = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 3)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val countdown = CountdownEntity(
            uuid = "cd-remind",
            title = "考试",
            eventAt = day,
            countDown = true,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = 1L,
            updatedAt = 1L,
            pinned = false,
        )
        repo.upsertCountdown(countdown)
        val reminder = repo.setCountdownReminder(countdown, enabled = true)
        assertNotNull(reminder)
        assertEquals(ReminderTypes.COUNTDOWN, reminder!!.type)
        assertNull(reminder.noteUuid)
        assertEquals(CountdownReminderMath.reminderUuid(countdown.uuid), reminder.uuid)
        assertTrue(scheduler.schedule(reminder))
        val stored = repo.countdownReminder(countdown.uuid)
        assertNotNull(stored)
        assertTrue(stored!!.enabled)
        assertEquals(CountdownReminderMath.fireAtOnDay(day), stored.eventAt)
        repo.setCountdownReminder(countdown, enabled = false)
        scheduler.cancel(reminder.requestCode)
        assertNull(repo.countdownReminder(countdown.uuid))
        repo.deleteCountdown(countdown.uuid)
        assertNull(repo.getCountdown(countdown.uuid))
    }
}
