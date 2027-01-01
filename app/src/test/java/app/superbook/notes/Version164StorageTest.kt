package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CountdownDuplicate
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.TagNotesSort
import app.superbook.notes.domain.TagNotesSortNote
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version164StorageTest {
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
            settings.setTagNotesSort(TagNotesSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setTagNotesSort(TagNotesSort.DEFAULT)
        }
    }

    @Test
    fun tagNameSearchKeepsVisibleTagsAndHidesLockedNotebookTags() = runBlocking {
        val open = repo.createNotebook("日记")
        val live = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "公开笔记"))),
        )
        val work = repo.addTagToNote(live.uuid, "工作会议")
        repo.addTagToNote(live.uuid, "Inbox")
        val unused = repo.createTag("未使用")

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定笔记"))),
        )
        repo.addTagToNote(secret.uuid, "秘密标签")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val visible = repo.visibleTags()
        assertTrue(visible.any { it.uuid == work.uuid })
        assertTrue(visible.any { it.uuid == unused.uuid })
        assertTrue(visible.none { it.name == "秘密标签" })
        assertEquals(listOf("工作会议"), TagNameSearch.filter(visible, "会议") { it.name }.map { it.name })
        assertEquals(listOf("Inbox"), TagNameSearch.filter(visible, "inbox") { it.name }.map { it.name })
        assertTrue(TagNameSearch.filter(visible, "秘密") { it.name }.isEmpty())
        assertTrue(TagNameSearch.filter(visible, "没有这个标签") { it.name }.isEmpty())

        val matched = TagNameSearch.filter(visible, "会议") { it.name }.single()
        repo.renameTag(matched.uuid, "例会")
        repo.setTagColor(matched.uuid, repo.visibleTags().first { it.uuid == matched.uuid }.color)
        assertEquals("例会", repo.getTag(matched.uuid)!!.name)
        repo.deleteTag(unused.uuid)
        assertTrue(repo.visibleTags().none { it.uuid == unused.uuid })

        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertTrue(repo.visibleTags().any { it.name == "秘密标签" })
        assertEquals(listOf("秘密标签"), TagNameSearch.filter(repo.visibleTags(), "秘密") { it.name }.map { it.name })
    }

    @Test
    fun tagNotesSearchFindsVisibleLiveNotesAndRemembersSort() = runBlocking {
        assertEquals(TagNotesSort.DEFAULT, settings.current().tagNotesSort)
        settings.setTagNotesSort(TagNotesSort.TITLE)
        assertEquals(TagNotesSort.TITLE, settings.current().tagNotesSort)
        settings.setTagNotesSort("nope")
        assertEquals(TagNotesSort.DEFAULT, settings.current().tagNotesSort)

        val diary = repo.createNotebook("日记")
        val older = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Zebra 购物"))),
        )
        val newer = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "Apple 日记正文牛奶"))),
        )
        val archived = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "牛奶已归档"))),
        )
        val trashed = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "牛奶已删除"))),
        )
        val tag = repo.addTagToNote(older.uuid, "会议")
        repo.addTagToNote(newer.uuid, "会议")
        repo.addTagToNote(archived.uuid, "会议")
        repo.addTagToNote(trashed.uuid, "会议")
        repo.archive(archived.uuid)
        repo.moveToTrash(trashed.uuid)

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密牛奶标题"))),
        )
        repo.addTagToNote(secret.uuid, "会议")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        assertEquals(listOf(older.uuid), repo.searchLiveNotesForTag(tag.uuid, "Zebra").map { it.uuid })
        assertEquals(listOf(newer.uuid), repo.searchLiveNotesForTag(tag.uuid, "牛奶").map { it.uuid })
        assertEquals(listOf(newer.uuid), repo.searchLiveNotesForTag(tag.uuid, "apple").map { it.uuid })
        assertTrue(repo.searchLiveNotesForTag(tag.uuid, "没有这个词").isEmpty())
        assertTrue(repo.searchLiveNotesForTag(tag.uuid, "牛奶").none { it.uuid == archived.uuid || it.uuid == trashed.uuid || it.uuid == secret.uuid })
        assertTrue(repo.searchLiveNotesForTag(tag.uuid, "秘密").isEmpty())
        assertTrue(repo.liveNotesForTag(tag.uuid).none { it.uuid == secret.uuid })
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))

        val listed = repo.liveNotesForTag(tag.uuid)
        val arranged = TagNotesSort.arrange(
            listed.map { TagNotesSortNote(it.uuid, repo.displayTitle(it), it.createdAt, it.updatedAt) },
            TagNotesSort.CREATED,
        )
        assertEquals(listed.map { it.uuid }.toSet(), arranged.map { it.uuid }.toSet())
        settings.setTagNotesSort(TagNotesSort.CREATED)
        assertEquals(TagNotesSort.CREATED, settings.current().tagNotesSort)

        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertEquals(listOf(secret.uuid), repo.searchLiveNotesForTag(tag.uuid, "秘密牛奶").map { it.uuid })
        assertTrue(repo.liveNotesForTag(tag.uuid).any { it.uuid == secret.uuid })
    }

    @Test
    fun countdownDuplicateCopiesDayReminderAndLeavesOriginal() = runBlocking {
        val bg = File(files.countdownBg, "orig-bg.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val original = CountdownEntity(
            uuid = "cd-birthday",
            title = "生日",
            eventAt = System.currentTimeMillis() + 10L * 24 * 60 * 60 * 1000,
            countDown = true,
            repeatYearly = true,
            backgroundPath = bg.absolutePath,
            createdAt = 1,
            updatedAt = 1,
            pinned = true,
        )
        repo.upsertCountdown(original)
        repo.setCountdownReminder(original, true)

        val result = repo.duplicateCountdown(original.uuid)
        val copy = result.copy
        assertNotEquals(original.uuid, copy.uuid)
        assertEquals(CountdownDuplicate.copyTitle("生日"), copy.title)
        assertEquals(original.eventAt, copy.eventAt)
        assertEquals(original.repeatYearly, copy.repeatYearly)
        assertEquals(original.pinned, copy.pinned)
        assertEquals(original.countDown, copy.countDown)
        assertTrue(result.originalHadReminder)
        assertTrue(result.reminderCopied)
        assertTrue(repo.countdownReminder(copy.uuid)?.enabled == true)
        assertTrue(repo.countdownReminder(original.uuid)?.enabled == true)
        assertEquals("生日", repo.getCountdown(original.uuid)!!.title)
        assertTrue(repo.getCountdown(original.uuid)!!.pinned)
        assertEquals(original.eventAt, repo.getCountdown(original.uuid)!!.eventAt)
        assertTrue(copy.backgroundPath != null && copy.backgroundPath != original.backgroundPath)
        assertTrue(File(copy.backgroundPath!!).isFile)
        assertTrue(bg.isFile)

        val quiet = CountdownEntity(
            uuid = "cd-quiet",
            title = "安静日",
            eventAt = original.eventAt,
            countDown = false,
            repeatYearly = false,
            backgroundPath = null,
            createdAt = 2,
            updatedAt = 2,
            pinned = false,
        )
        repo.upsertCountdown(quiet)
        val quietCopy = repo.duplicateCountdown(quiet.uuid)
        assertFalse(quietCopy.originalHadReminder)
        assertFalse(quietCopy.reminderCopied)
        assertTrue(repo.countdownReminder(quietCopy.copy.uuid) == null)
        assertEquals("安静日", repo.getCountdown(quiet.uuid)!!.title)
        assertFalse(repo.getCountdown(quiet.uuid)!!.pinned)
        assertEquals(2, repo.allCountdowns().count { it.title.endsWith("副本") })
    }
}
