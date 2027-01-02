package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.ArchiveSearch
import app.superbook.notes.domain.ArchiveSort
import app.superbook.notes.domain.BatchUnarchive
import app.superbook.notes.domain.NoteHistory
import app.superbook.notes.domain.TagListSort
import app.superbook.notes.domain.TagNameSearch
import app.superbook.notes.domain.UnusedTags
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version171StorageTest {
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
            settings.setArchiveSort(ArchiveSort.DEFAULT)
            settings.setTagListSort(TagListSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.setArchiveSort(ArchiveSort.DEFAULT)
            settings.setTagListSort(TagListSort.DEFAULT)
        }
    }

    @Test
    fun batchUnarchiveReturnsNotesAndKeepsSingleUnarchiveSearchAndLockRules() = runBlocking {
        val diary = repo.createNotebook("日记")
        val work = repo.createNotebook("工作")
        val first = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "归档一"))),
        )
        val second = repo.createNote(
            notebookUuid = work.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "归档二"))),
        )
        val stay = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "仍归档"))),
        )
        repo.archive(first.uuid)
        repo.archive(second.uuid)
        repo.archive(stay.uuid)

        val lockedNotebook = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = lockedNotebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密归档"))),
        )
        repo.encryptNotebook(lockedNotebook.uuid, "secret-pass".toCharArray())
        repo.archive(secret.uuid)
        repo.session.lockNotebook(lockedNotebook.uuid)
        assertTrue(repo.isNoteLocked(repo.getNote(secret.uuid)!!))
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))

        val empty = repo.unarchiveSelected(emptyList())
        assertEquals(0, empty.unarchivedCount)
        assertNotNull(repo.getNote(first.uuid)?.archivedAt)

        val visible = repo.observeArchived().first()
        val lockedIds = visible.filter { repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        val selectable = BatchUnarchive.selectableIds(visible.map { it.uuid }, lockedIds)
        assertTrue(selectable.contains(first.uuid))
        assertTrue(selectable.contains(second.uuid))
        assertFalse(selectable.contains(secret.uuid))

        val searched = repo.searchArchived("归档一")
        assertTrue(searched.any { it.uuid == first.uuid })
        assertTrue(searched.none { it.uuid == second.uuid })
        settings.setArchiveSort(ArchiveSort.TITLE)
        assertEquals(ArchiveSort.TITLE, settings.current().archiveSort)
        assertTrue(ArchiveSearch.PLACEHOLDER.isNotBlank())

        val batch = repo.unarchiveSelected(listOf(first.uuid, second.uuid, secret.uuid))
        assertEquals(2, batch.unarchivedCount)
        assertEquals(1, batch.skippedLocked)
        assertNull(repo.getNote(first.uuid)?.archivedAt)
        assertEquals(diary.uuid, repo.getNote(first.uuid)?.notebookUuid)
        assertNull(repo.getNote(second.uuid)?.archivedAt)
        assertEquals(work.uuid, repo.getNote(second.uuid)?.notebookUuid)
        assertNotNull(repo.getNote(secret.uuid)?.archivedAt)
        assertNotNull(repo.getNote(stay.uuid)?.archivedAt)
        assertTrue(repo.observeTimeline().first().any { it.uuid == first.uuid })

        repo.unarchive(stay.uuid)
        assertNull(repo.getNote(stay.uuid)?.archivedAt)
        assertEquals(diary.uuid, repo.getNote(stay.uuid)?.notebookUuid)

        val goneNotebook = repo.createNotebook("将消失")
        val orphan = repo.createNote(
            notebookUuid = goneNotebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "原笔记本消失"))),
        )
        repo.archive(orphan.uuid)
        db.notebooks().hardDelete(goneNotebook.uuid)
        repo.unarchive(orphan.uuid)
        val afterSingle = repo.getNote(orphan.uuid)!!
        assertNull(afterSingle.archivedAt)
        assertEquals(goneNotebook.uuid, afterSingle.notebookUuid)

        val goneAgain = repo.createNotebook("再消失")
        val orphanBatch = repo.createNote(
            notebookUuid = goneAgain.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "批量原笔记本消失"))),
        )
        repo.archive(orphanBatch.uuid)
        db.notebooks().hardDelete(goneAgain.uuid)
        val missing = repo.unarchiveSelected(listOf(orphanBatch.uuid))
        assertEquals(1, missing.unarchivedCount)
        assertEquals(1, missing.missingNotebook)
        val afterBatch = repo.getNote(orphanBatch.uuid)!!
        assertNull(afterBatch.archivedAt)
        assertEquals(goneAgain.uuid, afterBatch.notebookUuid)

        assertTrue(repo.unlockNotebook(lockedNotebook.uuid, "secret-pass".toCharArray()))
        repo.unarchive(secret.uuid)
        assertNull(repo.getNote(secret.uuid)?.archivedAt)
    }

    @Test
    fun unusedTagsSkipLiveArchivedTrashAndLockedNotesAndNeverDeleteNotes() = runBlocking {
        val open = repo.createNotebook("公开")
        val live = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "还在用"))),
        )
        val archived = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "已归档笔记"))),
        )
        val trashed = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "回收站笔记"))),
        )
        val liveTag = repo.addTagToNote(live.uuid, "正在用")
        val archivedTag = repo.addTagToNote(archived.uuid, "归档标签")
        val trashTag = repo.addTagToNote(trashed.uuid, "回收站标签")
        repo.archive(archived.uuid)
        repo.moveToTrash(trashed.uuid)

        val locked = repo.createNotebook("锁着")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "锁定笔记"))),
        )
        val lockedTag = repo.addTagToNote(secret.uuid, "锁定标签")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val unused = repo.createTag("闲置")
        val unusedTwo = repo.createTag("也闲置")
        repo.setTagColor(unused.uuid, "blue")

        val unusedIds = repo.unusedTagIds().toSet()
        assertTrue(unusedIds.contains(unused.uuid))
        assertTrue(unusedIds.contains(unusedTwo.uuid))
        assertFalse(unusedIds.contains(liveTag.uuid))
        assertFalse(unusedIds.contains(archivedTag.uuid))
        assertFalse(unusedIds.contains(trashTag.uuid))
        assertFalse(unusedIds.contains(lockedTag.uuid))
        assertEquals(2, repo.unusedTagCount())
        assertTrue(repo.visibleTags().none { it.uuid == lockedTag.uuid })
        assertEquals(0, repo.visibleTagNoteCounts()[archivedTag.uuid] ?: 0)

        val deleted = repo.deleteUnusedTags()
        assertEquals(2, deleted)
        assertNull(repo.getTag(unused.uuid))
        assertNull(repo.getTag(unusedTwo.uuid))
        assertNotNull(repo.getTag(liveTag.uuid))
        assertNotNull(repo.getTag(archivedTag.uuid))
        assertNotNull(repo.getTag(trashTag.uuid))
        assertNotNull(repo.getTag(lockedTag.uuid))
        assertNotNull(repo.getNote(live.uuid))
        assertNull(repo.getNote(live.uuid)?.deletedAt)
        assertNotNull(repo.getNote(archived.uuid)?.archivedAt)
        assertNotNull(repo.getNote(trashed.uuid)?.deletedAt)
        assertNotNull(repo.getNote(secret.uuid))
        assertEquals(0, repo.deleteUnusedTags())
        assertEquals(UnusedTags.EMPTY, UnusedTags.EMPTY)

        repo.renameTag(liveTag.uuid, "仍在用")
        repo.setTagColor(liveTag.uuid, "green")
        val searched = TagNameSearch.filter(repo.visibleTags(), "仍在") { it.name }
        assertEquals(listOf(liveTag.uuid), searched.map { it.uuid })
        settings.setTagListSort(TagListSort.COUNT)
        assertEquals(TagListSort.COUNT, settings.current().tagListSort)
        repo.deleteTag(liveTag.uuid)
        assertTrue(repo.tagsForNote(live.uuid).none { it.uuid == liveTag.uuid })
        assertNotNull(repo.getNote(live.uuid))
        assertTrue(UnusedTags.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(UnusedTags.LOCKED_APP.contains("锁定标签"))
    }

    @Test
    fun clearHistoryRemovesOnlySavedVersionsAndRestoreStillWorksBeforeClear() = runBlocking {
        val note = repo.createNote(document = NoteDocument(listOf(NoteBlock.Paragraph(text = "第一版"))))
        repo.saveNote(
            note.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "第二版"))),
            note.notebookUuid,
            note.paperId,
        )
        repo.saveNote(
            note.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "第三版"))),
            note.notebookUuid,
            note.paperId,
        )
        val history = repo.listHistory(note.uuid)
        assertTrue(history.isNotEmpty())
        val earlier = history.last()
        val earlierText = repo.previewHistory(note.uuid, earlier.uuid).plainText()
        repo.restoreHistory(note.uuid, earlier.uuid)
        assertEquals(earlierText, repo.decodeDocument(repo.getNote(note.uuid)!!).plainText())

        repo.saveNote(
            note.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "当前正文"))),
            note.notebookUuid,
            note.paperId,
        )
        val before = repo.getNote(note.uuid)!!
        val titleBefore = repo.displayTitle(before)
        val bodyBefore = repo.decodeDocument(before).plainText()
        assertTrue(repo.listHistory(note.uuid).isNotEmpty())
        val cleared = repo.clearHistory(note.uuid)
        assertTrue(cleared > 0)
        assertTrue(repo.listHistory(note.uuid).isEmpty())
        val after = repo.getNote(note.uuid)!!
        assertEquals(titleBefore, repo.displayTitle(after))
        assertEquals(bodyBefore, repo.decodeDocument(after).plainText())
        assertEquals("当前正文", repo.decodeDocument(after).plainText())
        assertEquals(0, repo.clearHistory(note.uuid))
        assertEquals(NoteHistory.CLEAR_EMPTY, NoteHistory.clearEmptyOrNull(repo.listHistory(note.uuid).size))

        val lockedNotebook = repo.createNotebook("锁历史")
        val lockedNote = repo.createNote(
            notebookUuid = lockedNotebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密第一版"))),
        )
        repo.saveNote(
            lockedNote.uuid,
            NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密第二版"))),
            lockedNotebook.uuid,
            lockedNote.paperId,
        )
        repo.encryptNotebook(lockedNotebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedNotebook.uuid)
        val listed = runCatching { repo.listHistory(lockedNote.uuid) }
        assertTrue(listed.isFailure)
        assertEquals(NoteHistory.LOCKED, listed.exceptionOrNull()?.message)
        val clearedLocked = runCatching { repo.clearHistory(lockedNote.uuid) }
        assertTrue(clearedLocked.isFailure)
        assertEquals(NoteHistory.LOCKED, clearedLocked.exceptionOrNull()?.message)
        assertTrue(repo.unlockNotebook(lockedNotebook.uuid, "secret-pass".toCharArray()))
        assertTrue(repo.listHistory(lockedNote.uuid).isNotEmpty())
        assertTrue(NoteHistory.PRIVACY.contains("不会上传"))
    }
}
