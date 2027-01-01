package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CountdownNameSearch
import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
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
class Version162StorageTest {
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
            settings.clearRecentOpens()
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.clearRecentOpens()
        }
    }

    @Test
    fun recentOpenSearchFindsOnlyLiveVisibleNotesAndClearKeepsNotes() = runBlocking {
        val diary = repo.createNotebook("日记")
        val milk = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶"))),
        )
        val apple = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "苹果清单"))),
        )
        val archived = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶已归档"))),
        )
        val trashed = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶已删除"))),
        )
        settings.rememberRecentOpen(milk.uuid, 4)
        settings.rememberRecentOpen(apple.uuid, 3)
        settings.rememberRecentOpen(archived.uuid, 2)
        settings.rememberRecentOpen(trashed.uuid, 1)
        repo.archive(archived.uuid)
        repo.moveToTrash(trashed.uuid)

        val found = repo.searchRecentOpens("买牛奶")
        assertEquals(listOf(milk.uuid), found.map { it.uuid })
        assertTrue(repo.searchRecentOpens("苹果").any { it.uuid == apple.uuid })
        assertTrue(repo.searchRecentOpens("没有这个词").isEmpty())
        assertTrue(repo.searchRecentOpens("买牛奶").none { it.uuid == archived.uuid || it.uuid == trashed.uuid })

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定正文牛奶"))),
        )
        settings.rememberRecentOpen(secret.uuid, 5)
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        assertTrue(repo.searchRecentOpens("牛奶").none { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))
        val lockedNotes = settings.current().recentOpens.mapNotNull { repo.getNote(it.uuid) }.associateBy { it.uuid }
        val visibleLocked = RecentOpenMath.visible(settings.current().recentOpens) { uuid ->
            val note = lockedNotes[uuid] ?: return@visible null
            val notebookId = note.notebookUuid
            val lockedNote = note.encrypted && (notebookId == null || !repo.session.isNotebookUnlocked(notebookId))
            RecentOpenCandidate(
                title = if (lockedNote) "" else repo.displayTitle(note),
                locked = lockedNote,
                deleted = note.deletedAt != null,
                archived = note.archivedAt != null,
            )
        }
        assertTrue(visibleLocked.any { it.uuid == secret.uuid && it.locked && it.title == RecentOpenMath.LOCKED_TITLE })
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertEquals(listOf(secret.uuid), repo.searchRecentOpens("锁定正文").map { it.uuid })

        val beforeClear = settings.current().recentOpens.map { it.uuid }
        assertTrue(beforeClear.contains(milk.uuid))
        settings.clearRecentOpens()
        assertTrue(settings.current().recentOpens.isEmpty())
        assertTrue(repo.getNote(milk.uuid)!!.deletedAt == null)
        assertTrue(repo.getNote(milk.uuid)!!.archivedAt == null)
        assertTrue(repo.getNote(apple.uuid) != null)
        assertTrue(repo.searchRecentOpens("买牛奶").isEmpty())

        settings.rememberRecentOpen(milk.uuid, 9)
        assertEquals(listOf(milk.uuid), settings.current().recentOpens.map { it.uuid })
        assertEquals(listOf(milk.uuid), repo.searchRecentOpens("牛奶").map { it.uuid })
        assertTrue(repo.observeFavorites().first().none { it.uuid == milk.uuid })
    }

    @Test
    fun countdownNameSearchKeepsPinEditDeleteAndReminderTargets() = runBlocking {
        val soon = System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000
        val birthday = CountdownEntity(
            uuid = "cd-birthday",
            title = "生日",
            eventAt = soon,
            countDown = true,
            repeatYearly = true,
            backgroundPath = null,
            createdAt = 1,
            updatedAt = 1,
            pinned = false,
        )
        val exam = CountdownEntity(
            uuid = "cd-exam",
            title = "Exam Day",
            eventAt = soon + 24L * 60 * 60 * 1000,
            countDown = true,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = 2,
            updatedAt = 2,
            pinned = true,
        )
        repo.upsertCountdown(birthday)
        repo.upsertCountdown(exam)
        repo.setCountdownReminder(exam, true)

        val all = repo.allCountdowns()
        assertEquals(listOf("生日"), CountdownNameSearch.filter(all, "生") { it.title }.map { it.title })
        assertEquals(listOf("Exam Day"), CountdownNameSearch.filter(all, "exam") { it.title }.map { it.title })
        assertTrue(CountdownNameSearch.filter(all, "没有这个日子") { it.title }.isEmpty())

        val matched = CountdownNameSearch.filter(all, "exam") { it.title }.single()
        repo.upsertCountdown(matched.copy(pinned = false, updatedAt = 3))
        assertFalse(repo.allCountdowns().first { it.uuid == exam.uuid }.pinned)
        repo.upsertCountdown(matched.copy(title = "期末考试", pinned = true, updatedAt = 4))
        assertEquals("期末考试", repo.allCountdowns().first { it.uuid == exam.uuid }.title)
        assertTrue(repo.countdownReminder(exam.uuid)?.enabled == true)
        repo.deleteCountdown(birthday.uuid)
        assertTrue(repo.allCountdowns().none { it.uuid == birthday.uuid })
        assertEquals(listOf("期末考试"), CountdownNameSearch.filter(repo.allCountdowns(), "期末") { it.title }.map { it.title })
    }
}
