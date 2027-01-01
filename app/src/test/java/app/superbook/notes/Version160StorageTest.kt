package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.CompletedTodoMove
import app.superbook.notes.domain.MarkdownCodec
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version160StorageTest {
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
            settings.setMoveCompletedTodosDown(false)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setMoveCompletedTodosDown(false)
        }
    }

    @Test
    fun moveCompletedTodosDefaultsOffAndMarkdownKeepsSavedOrder() = runBlocking {
        assertFalse(settings.current().moveCompletedTodosDown)
        settings.setMoveCompletedTodosDown(true)
        assertTrue(settings.current().moveCompletedTodosDown)

        val diary = repo.createNotebook("日记")
        val first = NoteBlock.Todo(id = "a", text = "已完成项", checked = true)
        val paragraph = NoteBlock.Paragraph(id = "p", text = "中间段落")
        val second = NoteBlock.Todo(id = "b", text = "未完成项", checked = false)
        val moved = CompletedTodoMove.placeAfterLastUnchecked(listOf(first, paragraph, second), "a")
        val note = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(moved),
        )
        val saved = repo.decodeDocument(repo.getNote(note.uuid)!!)
        assertEquals(listOf("p", "b", "a"), saved.blocks.map { it.id })
        val markdown = MarkdownCodec.exportDocument(saved)
        assertTrue(markdown.indexOf("中间段落") < markdown.indexOf("未完成项"))
        assertTrue(markdown.indexOf("未完成项") < markdown.indexOf("已完成项"))

        settings.setMoveCompletedTodosDown(false)
        assertFalse(settings.current().moveCompletedTodosDown)
    }

    @Test
    fun liveCountsUpdateAfterCreateMoveArchiveTrashRestoreAndDelete() = runBlocking {
        val diary = repo.createNotebook("日记")
        val work = repo.createNotebook("工作")
        val first = repo.createNote(notebookUuid = diary.uuid, document = NoteDocument(listOf(NoteBlock.Paragraph(text = "日记一"))))
        repo.createNote(notebookUuid = diary.uuid, document = NoteDocument(listOf(NoteBlock.Paragraph(text = "日记二"))))
        val loose = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "未分类笔记"))))

        var live = repo.observeActiveNotes().first()
        assertEquals(2, NotebookLiveCount.countForNotebook(live, diary.uuid))
        assertEquals(1, NotebookLiveCount.uncategorizedCount(live))

        repo.moveToNotebook(loose.uuid, diary.uuid)
        live = repo.observeActiveNotes().first()
        assertEquals(3, NotebookLiveCount.countForNotebook(live, diary.uuid))
        assertEquals(0, NotebookLiveCount.uncategorizedCount(live))

        repo.archive(first.uuid)
        live = repo.observeActiveNotes().first()
        assertEquals(2, NotebookLiveCount.countForNotebook(live, diary.uuid))

        repo.unarchive(first.uuid)
        live = repo.observeActiveNotes().first()
        assertEquals(3, NotebookLiveCount.countForNotebook(live, diary.uuid))

        repo.moveToTrash(first.uuid)
        live = repo.observeActiveNotes().first()
        assertEquals(2, NotebookLiveCount.countForNotebook(live, diary.uuid))

        repo.restore(first.uuid)
        live = repo.observeActiveNotes().first()
        assertEquals(3, NotebookLiveCount.countForNotebook(live, diary.uuid))

        repo.moveToNotebook(first.uuid, work.uuid)
        live = repo.observeActiveNotes().first()
        assertEquals(2, NotebookLiveCount.countForNotebook(live, diary.uuid))
        assertEquals(1, NotebookLiveCount.countForNotebook(live, work.uuid))

        repo.moveToTrash(first.uuid)
        repo.permanentlyDelete(first.uuid)
        live = repo.observeActiveNotes().first()
        assertEquals(0, NotebookLiveCount.countForNotebook(live, work.uuid))
        assertEquals(2, NotebookLiveCount.countForNotebook(live, diary.uuid))
    }

    @Test
    fun notebookSearchFindsOnlyLiveNotesInThatNotebook() = runBlocking {
        val diary = repo.createNotebook("日记")
        val work = repo.createNotebook("工作")
        val milk = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶"))),
        )
        repo.createNote(
            notebookUuid = work.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶也在工作本"))),
        )
        val archived = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶已归档"))),
        )
        repo.archive(archived.uuid)
        val trashed = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶已删除"))),
        )
        repo.moveToTrash(trashed.uuid)
        val loose = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "买牛奶未分类"))))

        val inDiary = repo.searchInNotebook(diary.uuid, "买牛奶")
        assertEquals(listOf(milk.uuid), inDiary.map { it.uuid })
        assertTrue(repo.searchInNotebook(diary.uuid, "工作本").isEmpty())
        assertEquals(listOf(loose.uuid), repo.searchInNotebook(null, "未分类").map { it.uuid })
        assertTrue(repo.searchInNotebook(diary.uuid, "没有这个词").isEmpty())

        val locked = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定正文牛奶"))),
        )
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)
        assertTrue(repo.searchInNotebook(locked.uuid, "牛奶").isEmpty())
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))
        repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray())
        assertEquals(listOf(secret.uuid), repo.searchInNotebook(locked.uuid, "牛奶").map { it.uuid })
    }
}
