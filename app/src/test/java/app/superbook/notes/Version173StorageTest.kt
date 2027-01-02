package app.superbook.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.AppDatabase
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.ArchiveExport
import app.superbook.notes.domain.ArchiveSearch
import app.superbook.notes.domain.ArchiveSort
import app.superbook.notes.domain.BatchRemoveRecent
import app.superbook.notes.domain.BatchRemoveTag
import app.superbook.notes.domain.BatchUnarchive
import app.superbook.notes.domain.RecentOpenSort
import app.superbook.notes.domain.TagNotesExport
import app.superbook.notes.domain.TagNotesSearch
import app.superbook.notes.domain.TagNotesSort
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
class Version173StorageTest {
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
            settings.setArchiveSort(ArchiveSort.DEFAULT)
            settings.setTagNotesSort(TagNotesSort.DEFAULT)
            settings.setRecentOpenSort(RecentOpenSort.DEFAULT)
        }
    }

    @After
    fun tearDown() {
        db.close()
        runBlocking {
            settings.clearLock()
            settings.clearRecentOpens()
            settings.setArchiveSort(ArchiveSort.DEFAULT)
            settings.setTagNotesSort(TagNotesSort.DEFAULT)
            settings.setRecentOpenSort(RecentOpenSort.DEFAULT)
        }
    }

    @Test
    fun archiveExportWritesVisibleTitlesAndBodiesAndKeepsArchiveActions() = runBlocking {
        val open = repo.createNotebook("公开")
        val first = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "可见归档标题"), NoteBlock.Paragraph(text = "可见归档正文"))),
        )
        val second = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "另一条归档"), NoteBlock.Paragraph(text = "第二段归档正文"))),
        )
        val live = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "未归档笔记"))),
        )
        repo.archive(first.uuid)
        repo.archive(second.uuid)

        val locked = repo.createNotebook("锁着")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密归档标题"), NoteBlock.Paragraph(text = "秘密归档正文"))),
        )
        repo.archive(secret.uuid)
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val plan = repo.archiveExportPlan()
        assertEquals(2, plan.exported)
        assertEquals(1, plan.skippedLocked)
        val markdown = ArchiveExport.markdown(plan.items)
        assertTrue(markdown.contains("可见归档标题") || markdown.contains(repo.displayTitle(repo.getNote(first.uuid)!!)))
        assertTrue(markdown.contains("可见归档正文"))
        assertTrue(markdown.contains("第二段归档正文"))
        assertFalse(markdown.contains("秘密归档标题"))
        assertFalse(markdown.contains("秘密归档正文"))
        assertFalse(markdown.contains("未归档笔记"))
        assertTrue(markdown.contains("不是加密备份"))

        val searched = repo.searchArchived("可见归档标题")
        assertTrue(searched.any { it.uuid == first.uuid })
        assertTrue(searched.none { it.uuid == second.uuid })
        settings.setArchiveSort(ArchiveSort.TITLE)
        assertEquals(ArchiveSort.TITLE, settings.current().archiveSort)
        assertTrue(ArchiveSearch.PLACEHOLDER.isNotBlank())

        val visible = repo.observeArchived().first()
        val lockedIds = visible.filter { repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        val selectable = BatchUnarchive.selectableIds(visible.map { it.uuid }, lockedIds)
        assertTrue(selectable.contains(first.uuid))
        assertFalse(selectable.contains(secret.uuid))

        repo.unarchive(second.uuid)
        assertNull(repo.getNote(second.uuid)?.archivedAt)
        repo.archive(second.uuid)
        val batch = repo.unarchiveSelected(listOf(first.uuid, secret.uuid))
        assertEquals(1, batch.unarchivedCount)
        assertEquals(1, batch.skippedLocked)
        assertNull(repo.getNote(first.uuid)?.archivedAt)
        assertNotNull(repo.getNote(secret.uuid)?.archivedAt)
        repo.archive(first.uuid)

        repo.unarchive(first.uuid)
        repo.unarchive(second.uuid)
        val empty = repo.archiveExportPlan()
        assertEquals(0, empty.exported)
        assertEquals(1, empty.skippedLocked)
        assertEquals(ArchiveExport.EMPTY, ArchiveExport.resultMessage(0, 0))
        assertTrue(ArchiveExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(ArchiveExport.LOCKED_APP.contains("秘密归档标题"))

        assertTrue(repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.archiveExportPlan()
        assertEquals(1, unlocked.exported)
        assertEquals(0, unlocked.skippedLocked)
        assertTrue(ArchiveExport.markdown(unlocked.items).contains("秘密归档正文"))
        assertNotNull(repo.getNote(live.uuid))
        assertNull(repo.getNote(live.uuid)?.archivedAt)
    }

    @Test
    fun tagNotesExportWritesVisibleTitlesAndBodiesAndKeepsTagActions() = runBlocking {
        val open = repo.createNotebook("公开")
        val first = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "可见标签标题"), NoteBlock.Paragraph(text = "可见标签正文"))),
        )
        val second = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "另一条标签"), NoteBlock.Paragraph(text = "第二段标签正文"))),
        )
        val stay = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "仍带标签"))),
        )
        val other = repo.createNote(
            notebookUuid = open.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "其他标签笔记"))),
        )
        val work = repo.addTagToNote(first.uuid, "工作")
        repo.addTagToNote(second.uuid, "工作")
        repo.addTagToNote(stay.uuid, "工作")
        repo.addTagToNote(other.uuid, "生活")
        val extra = repo.addTagToNote(first.uuid, "重要")

        val locked = repo.createNotebook("锁着")
        val secret = repo.createNote(
            notebookUuid = locked.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密标签标题"), NoteBlock.Paragraph(text = "秘密标签正文"))),
        )
        repo.addTagToNote(secret.uuid, "工作")
        repo.encryptNotebook(locked.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(locked.uuid)

        val plan = repo.tagNotesExportPlan(work.uuid)
        assertEquals(3, plan.exported)
        assertEquals(1, plan.skippedLocked)
        assertEquals("工作", plan.tagName)
        val markdown = TagNotesExport.markdown(plan.items, plan.tagName)
        assertTrue(markdown.contains("可见标签正文"))
        assertTrue(markdown.contains("第二段标签正文"))
        assertFalse(markdown.contains("秘密标签标题"))
        assertFalse(markdown.contains("秘密标签正文"))
        assertFalse(markdown.contains("其他标签笔记"))
        assertTrue(markdown.contains("不是加密备份"))

        val searched = repo.searchLiveNotesForTag(work.uuid, "可见标签标题")
        assertTrue(searched.any { it.uuid == first.uuid })
        assertTrue(searched.none { it.uuid == second.uuid })
        settings.setTagNotesSort(TagNotesSort.TITLE)
        assertEquals(TagNotesSort.TITLE, settings.current().tagNotesSort)
        assertTrue(TagNotesSearch.PLACEHOLDER.isNotBlank())

        val visible = repo.liveNotesForTag(work.uuid)
        val lockedIds = visible.filter { repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        val selectable = BatchRemoveTag.selectableIds(visible.map { it.uuid }, lockedIds)
        assertTrue(selectable.contains(first.uuid))
        assertFalse(selectable.contains(secret.uuid))

        val removed = repo.removeTagFromSelected(work.uuid, listOf(second.uuid, secret.uuid))
        assertEquals(1, removed.changedCount)
        assertEquals(1, removed.skippedLocked)
        assertTrue(repo.tagsForNote(second.uuid).none { it.uuid == work.uuid })
        assertTrue(repo.tagsForNote(first.uuid).any { it.uuid == extra.uuid })
        assertNotNull(repo.getNote(second.uuid))
        repo.addTagToNote(second.uuid, "工作")

        repo.removeTagFromSelected(work.uuid, listOf(first.uuid, second.uuid, stay.uuid))
        val empty = repo.tagNotesExportPlan(work.uuid)
        assertEquals(0, empty.exported)
        assertEquals(1, empty.skippedLocked)
        assertEquals(TagNotesExport.EMPTY, TagNotesExport.resultMessage(0, 0))
        assertTrue(TagNotesExport.refuseIfAppLocked(true, false)!!.contains("解锁"))
        assertFalse(TagNotesExport.LOCKED_APP.contains("秘密标签标题"))
        assertFalse(TagNotesExport.LOCKED_APP.contains("工作"))

        assertTrue(repo.unlockNotebook(locked.uuid, "secret-pass".toCharArray()))
        val unlocked = repo.tagNotesExportPlan(work.uuid)
        assertEquals(1, unlocked.exported)
        assertEquals(0, unlocked.skippedLocked)
        assertTrue(TagNotesExport.markdown(unlocked.items, unlocked.tagName).contains("秘密标签正文"))
        assertNotNull(repo.getNote(other.uuid))
    }

    @Test
    fun removeSelectedRecentOpensKeepsNotesAndHonorsSearchSortAndLocks() = runBlocking {
        val diary = repo.createNotebook("日记")
        val work = repo.createNotebook("工作")
        val first = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "最近一"))),
        )
        val second = repo.createNote(
            notebookUuid = work.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "最近二"))),
        )
        val stay = repo.createNote(
            notebookUuid = diary.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "仍最近"))),
        )
        settings.rememberRecentOpen(first.uuid, 30)
        settings.rememberRecentOpen(second.uuid, 20)
        settings.rememberRecentOpen(stay.uuid, 10)

        val lockedNotebook = repo.createNotebook("私密")
        val secret = repo.createNote(
            notebookUuid = lockedNotebook.uuid,
            document = NoteDocument(listOf(NoteBlock.Paragraph(text = "秘密最近"))),
        )
        settings.rememberRecentOpen(secret.uuid, 40)
        repo.encryptNotebook(lockedNotebook.uuid, "secret-pass".toCharArray())
        repo.session.lockNotebook(lockedNotebook.uuid)
        assertTrue(repo.isNoteLocked(repo.getNote(secret.uuid)!!))
        assertEquals("加密笔记", repo.displayTitle(repo.getNote(secret.uuid)!!))

        val empty = repo.removeSelectedRecentOpens(emptyList())
        assertEquals(0, empty.removedCount)
        assertTrue(settings.current().recentOpens.any { it.uuid == first.uuid })

        val recentIds = settings.current().recentOpens.map { it.uuid }
        val lockedIds = recentIds.mapNotNull { id ->
            val note = repo.getNote(id) ?: return@mapNotNull null
            if (repo.isNoteLocked(note)) id else null
        }.toSet()
        val selectable = BatchRemoveRecent.selectableIds(recentIds, lockedIds)
        assertTrue(selectable.contains(first.uuid))
        assertTrue(selectable.contains(second.uuid))
        assertFalse(selectable.contains(secret.uuid))

        val searched = repo.searchRecentOpens("最近一")
        assertTrue(searched.any { it.uuid == first.uuid })
        assertTrue(searched.none { it.uuid == second.uuid })
        settings.setRecentOpenSort(RecentOpenSort.TITLE)
        assertEquals(RecentOpenSort.TITLE, settings.current().recentOpenSort)

        val batch = repo.removeSelectedRecentOpens(listOf(first.uuid, second.uuid, secret.uuid))
        assertEquals(2, batch.removedCount)
        assertEquals(1, batch.skippedLocked)
        assertTrue(settings.current().recentOpens.none { it.uuid == first.uuid })
        assertTrue(settings.current().recentOpens.none { it.uuid == second.uuid })
        assertTrue(settings.current().recentOpens.any { it.uuid == secret.uuid })
        assertTrue(settings.current().recentOpens.any { it.uuid == stay.uuid })
        assertNotNull(repo.getNote(first.uuid))
        assertNull(repo.getNote(first.uuid)?.deletedAt)
        assertEquals(diary.uuid, repo.getNote(first.uuid)?.notebookUuid)
        assertNotNull(repo.getNote(second.uuid))
        assertEquals(work.uuid, repo.getNote(second.uuid)?.notebookUuid)
        assertTrue(repo.observeTimeline().first().any { it.uuid == first.uuid })

        settings.clearRecentOpens()
        assertTrue(settings.current().recentOpens.isEmpty())
        assertNotNull(repo.getNote(stay.uuid))
        settings.rememberRecentOpen(stay.uuid, 50)
        assertTrue(settings.current().recentOpens.any { it.uuid == stay.uuid })

        assertTrue(repo.unlockNotebook(lockedNotebook.uuid, "secret-pass".toCharArray()))
        settings.rememberRecentOpen(secret.uuid, 60)
        val afterUnlock = repo.removeSelectedRecentOpens(listOf(secret.uuid))
        assertEquals(1, afterUnlock.removedCount)
        assertTrue(settings.current().recentOpens.none { it.uuid == secret.uuid })
        assertNotNull(repo.getNote(secret.uuid))
        assertEquals(lockedNotebook.uuid, repo.getNote(secret.uuid)?.notebookUuid)
    }
}
